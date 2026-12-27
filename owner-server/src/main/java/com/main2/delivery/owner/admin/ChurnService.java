package com.main2.delivery.owner.admin;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.owner.admin.dto.ChurnCustomerResponse;
import com.main2.delivery.owner.admin.dto.ChurnModelScoreResponse;
import com.main2.delivery.owner.admin.dto.ChurnOverviewResponse;
import com.main2.delivery.owner.admin.dto.ChurnRunResponse;
import com.main2.delivery.owner.client.ChurnMlClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.mldata.MlDataException;
import com.main2.delivery.owner.mldata.MlDataNotFoundException;
import com.main2.delivery.owner.mldata.MlDataStore;

import lombok.extern.slf4j.Slf4j;

// 고객 이탈 예측 (DUDU-130)
//   학습: [지금-90일, 지금-30일) 60일 행동 → 특징 / [지금-30일, 지금) 주문이 없으면 이탈(정답)
//   예측: [지금-60일, 지금) 60일 행동 → 앞으로 30일 이탈 확률
// 흐름: 특징 SQL → CSV 2개를 저장소(배포 S3 / 개발 폴더)에 올림 → ml-python 호출(폴더 이름만)
//       → ml-python 이 CSV 로 학습·예측하고 predictions.csv 를 올림 → 그걸 읽어 churn_run·churn_prediction 에 저장
//   ml-python 은 DB 에 직접 붙지 않음. 저장소엔 날짜별 폴더(churn/20261223-070000/)가 쌓임 (S3 수명 주기로 30일 뒤 삭제)
// 트랜잭션은 저장(ChurnRepository.save)에만: ml 호출(수 초)하는 동안 DB 연결을 잡고 있지 않게
@Slf4j
@Service
public class ChurnService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    // 위험 구간 (DUDU-136·140): 주의 60~80%, 위험 80~90%. 90% 이상은 이미 떠난 것과 같아 목록·집계에서 뺌
    public static final double HIGH_RISK = 0.8;
    public static final double MEDIUM_RISK = 0.6;
    public static final double GONE = 0.9;
    private static final int MAX_LIMIT = 200;
    private static final DateTimeFormatter RUN_KEY = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final ChurnFeatureRepository churnFeatureRepository;
    private final ChurnRepository churnRepository;
    private final ChurnMlClient churnMlClient;
    private final MlDataStore mlDataStore;
    private final int windowDays;    // 특징을 모으는 기간
    private final int horizonDays;   // 이탈로 보는 주문 없는 기간
    private final int minTrainRows;
    private final int activeDays;    // 마지막 접속이 이 안인 고객만 (DUDU-136)

    // 매일 07시 실행과 관리자 버튼이 겹치지 않게 (서버 한 대 기준. 여러 대면 DB 락으로)
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ChurnService(ChurnFeatureRepository churnFeatureRepository, ChurnRepository churnRepository,
            ChurnMlClient churnMlClient, MlDataStore mlDataStore,
            @Value("${ddip.churn.window-days:60}") int windowDays,
            @Value("${ddip.churn.horizon-days:30}") int horizonDays,
            @Value("${ddip.churn.min-train-rows:50}") int minTrainRows,
            @Value("${ddip.churn.active-days:30}") int activeDays) {
        this.churnFeatureRepository = churnFeatureRepository;
        this.churnRepository = churnRepository;
        this.churnMlClient = churnMlClient;
        this.mlDataStore = mlDataStore;
        this.windowDays = windowDays;
        this.horizonDays = horizonDays;
        this.minTrainRows = minTrainRows;
        this.activeDays = activeDays;
    }

    // 학습·예측 한 번. triggerType: SCHEDULED(매일 07시) / MANUAL(관리자 버튼)
    public ChurnOverviewResponse run(String triggerType) {
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(OwnerErrorCode.CHURN_RUNNING);
        }
        try {
            LocalDateTime now = LocalDateTime.now(KST);
            LocalDateTime trainEnd = now.minusDays(horizonDays);
            Map<Long, Map<String, Object>> trainFeatures = churnFeatureRepository.features(trainEnd.minusDays(windowDays), trainEnd, activeDays);
            Set<Long> ordered = churnFeatureRepository.orderedUsers(trainEnd, now);
            Map<Long, Map<String, Object>> predictFeatures = churnFeatureRepository.features(now.minusDays(windowDays), now, activeDays);
            if (trainFeatures.size() < minTrainRows || predictFeatures.isEmpty()) {
                throw new BusinessException(OwnerErrorCode.CHURN_NOT_ENOUGH_DATA);
            }

            // CSV 2개 올리기 → ml-python 에는 폴더 이름만
            String runKey = now.format(RUN_KEY);
            String folder = "churn/" + runKey + "/";
            upload(folder + "train.csv", ChurnCsv.features(trainFeatures, ordered));
            upload(folder + "predict.csv", ChurnCsv.features(predictFeatures, null));

            long started = System.currentTimeMillis();
            ChurnMlClient.Result result = churnMlClient.run(runKey);
            List<ChurnCsv.Prediction> predictions = readPredictions(result.predictionsKey());

            // [user_id, probability, reasons, orders, days_since_last_order]
            List<Object[]> rows = new ArrayList<>(predictions.size());
            for (ChurnCsv.Prediction p : predictions) {
                Map<String, Object> features = predictFeatures.get(p.userId());
                if (features == null) {   // 올린 CSV 에 없던 고객 (있으면 안 됨)
                    continue;
                }
                rows.add(new Object[] {
                        p.userId(), p.probability(), reasonText(p.reasons(), features),
                        ((Number) features.get("orders")).intValue(), features.get("days_since_last_order")});
            }
            long runId = churnRepository.save(result, runKey, triggerType, now, rows);
            log.info("이탈 예측 완료 run={} key={} 모델 {} 학습 {}명 예측 {}명 AUC {} ({}ms)", runId, runKey, result.bestModel(),
                    trainFeatures.size(), rows.size(), result.metrics().auc(), System.currentTimeMillis() - started);
            return overview(50);
        } finally {
            running.set(false);
        }
    }

    public ChurnOverviewResponse overview(int limit) {
        Optional<ChurnRepository.Run> latest = churnRepository.latestRun();
        if (latest.isEmpty()) {
            return ChurnOverviewResponse.empty();
        }
        ChurnRepository.Run run = latest.get();
        long high = churnRepository.countBetween(run.runId(), HIGH_RISK, GONE);
        long medium = churnRepository.countBetween(run.runId(), MEDIUM_RISK, HIGH_RISK);
        List<ChurnCustomerResponse> customers = churnRepository.topCustomers(run.runId(), MEDIUM_RISK, GONE,
                Math.max(1, Math.min(limit, MAX_LIMIT)));
        return ChurnOverviewResponse.builder()
                .run(toResponse(run))
                .highRisk(high)
                .mediumRisk(medium)
                .customers(customers)
                .build();
    }

    // 인사이트 카드용: 마지막 실행 (없으면 empty)
    public Optional<ChurnRepository.Run> latestRun() {
        return churnRepository.latestRun();
    }

    public long highRiskCount(long runId) {
        return churnRepository.countBetween(runId, HIGH_RISK, GONE);
    }

    private void upload(String key, String csv) {
        try {
            mlDataStore.write(key, csv);
        } catch (MlDataException e) {
            log.warn("이탈 예측 CSV 업로드 실패 : {}", e.getMessage());
            throw new BusinessException(OwnerErrorCode.CHURN_RUN_FAILED);
        }
    }

    private List<ChurnCsv.Prediction> readPredictions(String key) {
        try {
            return ChurnCsv.predictions(mlDataStore.read(key));
        } catch (MlDataNotFoundException e) {
            log.warn("이탈 예측 결과 CSV 없음 : {}", key);
            throw new BusinessException(OwnerErrorCode.CHURN_RUN_FAILED);
        } catch (MlDataException e) {
            log.warn("이탈 예측 결과 CSV 읽기 실패 : {}", e.getMessage());
            throw new BusinessException(OwnerErrorCode.CHURN_RUN_FAILED);
        }
    }

    // ["activity_recent14", "payment_fail"] + 그 고객의 값 → "최근 14일 활동 3회 · 결제 실패 2회"
    private String reasonText(List<String> reasons, Map<String, Object> features) {
        if (reasons == null || reasons.isEmpty()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String name : reasons) {
            parts.add(ChurnFeatureLabels.describe(name, features.get(name)));
        }
        String text = String.join(" · ", parts);
        return text.length() > 200 ? text.substring(0, 200) : text;
    }

    private ChurnRunResponse toResponse(ChurnRepository.Run run) {
        Map<String, Double> importance = new LinkedHashMap<>();
        run.importance().forEach((name, value) -> importance.put(ChurnFeatureLabels.label(name), value));
        List<ChurnModelScoreResponse> scores = new ArrayList<>();
        for (ChurnMlClient.ModelScore score : run.models()) {
            scores.add(ChurnModelScoreResponse.from(score));
        }
        return ChurnRunResponse.builder()
                .runId(run.runId())
                .modelVersion(run.modelVersion())
                .runKey(run.runKey())
                .bestModel(run.bestModel())
                .models(scores)
                .auc(run.auc())
                .top10Precision(run.top10Precision())
                .baseRate(run.baseRate())
                .trainRows(run.trainRows())
                .testRows(run.testRows())
                .predictRows(run.predictRows())
                .importance(importance)
                .triggerType(run.triggerType())
                .ranAt(run.ranAt())
                .build();
    }
}
