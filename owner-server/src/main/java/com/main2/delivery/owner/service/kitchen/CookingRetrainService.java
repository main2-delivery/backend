package com.main2.delivery.owner.service.kitchen;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.owner.client.CookingRetrainClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.kitchen.CookingModelRepository;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository.Sample;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// 조리 시간 모델 재학습 (DUDU-116 노트북 07 자동 재학습, V30)
// 1) 이 source 의 마지막 재학습 이후 조리 완료분을 오래된 순으로 모음 (실제 = 배속 1, 시연 = 배속 > 1 따로)
// 2) 앞 70% 학습, 뒤 30% 교체 검증 → ml-python 이 지금 모델 위에 보정층 학습 + 같은 검증 구간에서 기존·후보 비교
// 3) 통과(MAE·Pinball 악화 X + 평균 개선 0.5% 이상 + P75 완료율)면 ml-python 이 교체 → 결과를 cooking_model 에 기록
@Slf4j
@Service
public class CookingRetrainService {

    public static final int MANUAL_MINIMUM = 15;    // ml-python 최소 (학습 10 + 검증 5)
    static final int MAX_SAMPLES = 500;
    static final double GATE_RATIO = 0.3;
    private static final LocalDateTime BEGINNING = LocalDateTime.of(2000, 1, 1, 0, 0);
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final CookingSampleRepository sampleRepository;
    private final CookingModelRepository modelRepository;
    private final CookingModelWriter modelWriter;
    private final CookingRetrainClient retrainClient;
    private final JsonMapper jsonMapper;
    private final int autoMinimum;
    private final ReentrantLock running = new ReentrantLock();

    public CookingRetrainService(CookingSampleRepository sampleRepository, CookingModelRepository modelRepository,
            CookingModelWriter modelWriter, CookingRetrainClient retrainClient, JsonMapper jsonMapper,
            @Value("${ddip.kitchen.retrain.min-samples:30}") int autoMinimum) {
        this.sampleRepository = sampleRepository;
        this.modelRepository = modelRepository;
        this.modelWriter = modelWriter;
        this.retrainClient = retrainClient;
        this.jsonMapper = jsonMapper;
        this.autoMinimum = Math.max(MANUAL_MINIMUM, autoMinimum);
    }

    public int autoMinimum() {
        return autoMinimum;
    }

    // 마지막 재학습 이후 새로 쌓인 표본 수
    public long pendingCount(CookingDataSource source) {
        double[] speed = speedRange(source);
        return sampleRepository.countSamples(after(source), speed[0], speed[1]);
    }

    // 자동: 새 완료가 autoMinimum(30) 이상 쌓였을 때만. 다른 재학습이 돌고 있으면 건너뜀
    public Optional<CookingModelEntity> retrainIfDue(CookingDataSource source) {
        if (pendingCount(source) < autoMinimum || !running.tryLock()) {
            return Optional.empty();
        }
        try {
            return Optional.of(run(source, autoMinimum));
        } finally {
            running.unlock();
        }
    }

    // 관리자 [지금 재학습]: 15건 이상이면 바로
    public CookingModelEntity retrainNow(CookingDataSource source) {
        if (!running.tryLock()) {
            throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_RUNNING);
        }
        try {
            return run(source, MANUAL_MINIMUM);
        } finally {
            running.unlock();
        }
    }

    // 관리자 [시연 데이터로 재학습] (CookingDemoRetrainService): 만든 표본으로 같은 학습·검증·기록. 다른 재학습과 동시에 안 돎
    public CookingModelEntity retrainWith(CookingDataSource source, List<Map<String, Object>> rows, LocalDateTime until) {
        if (!running.tryLock()) {
            throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_RUNNING);
        }
        try {
            return train(source, rows, until);
        } finally {
            running.unlock();
        }
    }

    private CookingModelEntity run(CookingDataSource source, int minimum) {
        double[] speed = speedRange(source);
        List<Sample> samples = sampleRepository.samples(after(source), speed[0], speed[1], MAX_SAMPLES);
        if (samples.size() < minimum) {
            throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_NOT_ENOUGH);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Sample s : samples) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("features", parse(s.getFeatures()));
            row.put("actual_minutes", s.getMinutes().doubleValue());
            rows.add(row);
        }
        return train(source, rows, time(samples.get(samples.size() - 1).getCookedAt()));
    }

    // rows: 오래된 순 {features, actual_minutes}. until: 쓴 표본의 마지막 완료 시각 (다음 표본은 이 뒤부터)
    private CookingModelEntity train(CookingDataSource source, List<Map<String, Object>> rows, LocalDateTime until) {
        // 시간순으로 나눔: 학습이 검증보다 앞선 주문만 보게 (미래 정보 X)
        int gate = Math.max(5, (int) Math.round(rows.size() * GATE_RATIO));
        List<Map<String, Object>> train = rows.subList(0, rows.size() - gate);
        List<Map<String, Object>> check = rows.subList(rows.size() - gate, rows.size());

        CookingRetrainClient.Result r = retrainClient.retrain(source.code(), train, check);
        CookingModelEntity saved = modelWriter.record(CookingModelEntity.of(r.version(), source, r.baseVersion(), r.promoted(),
                train.size(), check.size(), until, scores(r.oldScores()), scores(r.newScores()), r.seconds(), LocalDateTime.now()));
        log.info("조리 모델 재학습 source={} {} → {} {} MAE {} → {}", source, r.baseVersion(), r.version(),
                r.promoted() ? "교체" : "유지", round(r.oldScores().mae()), round(r.newScores().mae()));
        return saved;
    }

    public Optional<CookingModelEntity> active(CookingDataSource source) {
        return modelRepository.active(source);
    }

    public List<CookingModelEntity> recent(int size) {
        return modelRepository.recent(PageRequest.of(0, size));
    }

    // 다음 표본 시작: 이 source 의 마지막 재학습(교체·탈락 모두)에 쓴 마지막 완료 시각
    private LocalDateTime after(CookingDataSource source) {
        List<CookingModelEntity> latest = modelRepository.latest(source, PageRequest.of(0, 1));
        return latest.isEmpty() ? BEGINNING : latest.get(0).getTrainedUntil();
    }

    // 실제 = 배속 1, 시연 = 배속 1 초과 (V29 CHECK: 1~60)
    static double[] speedRange(CookingDataSource source) {
        return source == CookingDataSource.REAL ? new double[] {1, 1} : new double[] {1.0001, 60};
    }

    private Map<String, Object> parse(String json) {
        try {
            return jsonMapper.readValue(json, MAP);
        } catch (JacksonException e) {
            throw new IllegalStateException("조리 예측 입력(features) JSON 을 읽지 못했습니다.", e);
        }
    }

    static LocalDateTime time(Object value) {
        if (value instanceof LocalDateTime t) {
            return t;
        }
        if (value instanceof Timestamp t) {
            return t.toLocalDateTime();
        }
        throw new IllegalStateException("조리 완료 시각 형식 오류: " + value);
    }

    private static CookingModelEntity.Scores scores(CookingRetrainClient.Scores s) {
        return new CookingModelEntity.Scores(s.mae(), s.pinball(), s.coverage());
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
