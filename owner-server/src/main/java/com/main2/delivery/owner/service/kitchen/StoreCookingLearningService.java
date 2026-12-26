package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.core.entity.CookingModelStatus;
import com.main2.delivery.core.entity.CookingStoreModelEntity;
import com.main2.delivery.owner.client.StoreCookingModelClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository.Sample;
import com.main2.delivery.owner.repository.kitchen.CookingStoreModelRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// 매장별 조리 시간 학습 (DUDU-116 매장별 학습, V34)
// 1) 이 매장에서 점주가 직접 접수·조리 완료한 주문이 마지막 매장 학습 이후 30건 쌓이면 학습 (전체 매장 합산 X)
// 2) 최근 30건을 시간순으로 앞 70%(21) 학습 / 뒤 30%(9) 검증 → ml-python 이 지금 모델 위에 매장 보정층 + 같은 검증 주문으로 비교
// 3) 공통 재학습과 같은 교체 기준(MAE·Pinball 악화 X + 평균 개선 0.5% + P75 완료율)을 통과하면 ACTIVE, 아니면 REJECTED(기존 유지)
// 학습 성공(기록 남음)과 모델 적용 성공(ACTIVE)은 다름: 점주 화면 전환·안내 팝업은 ACTIVE 일 때만
@Slf4j
@Service
@RequiredArgsConstructor
public class StoreCookingLearningService {

    public static final int REQUIRED = 30;
    private static final LocalDateTime BEGINNING = LocalDateTime.of(2000, 1, 1, 0, 0);
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final CookingSampleRepository sampleRepository;
    private final CookingStoreModelRepository storeModelRepository;
    private final StoreCookingModelWriter writer;
    private final StoreCookingModelClient client;
    private final JsonMapper jsonMapper;
    private final Set<String> running = ConcurrentHashMap.newKeySet();   // 같은 매장·source 동시 학습 방지 (자동·관리자)

    // 화면 표시용 상태: 유효 건수(마지막 학습 이후), 지금 적용된 매장 모델, 마지막 학습 기록
    public State state(Long storeId, CookingDataSource source) {
        return new State(storeId, source, (int) Math.min(Integer.MAX_VALUE, pending(storeId, source)), REQUIRED,
                storeModelRepository.active(storeId, source).orElse(null), latest(storeId, source).orElse(null),
                running.contains(storeId + ":" + source));
    }

    public long pending(Long storeId, CookingDataSource source) {
        double[] speed = CookingRetrainService.speedRange(source);
        return sampleRepository.countStoreSamples(storeId, after(storeId, source), speed[0], speed[1]);
    }

    public List<Long> candidates(CookingDataSource source) {
        double[] speed = CookingRetrainService.speedRange(source);
        return sampleRepository.storesWithSamples(BEGINNING, speed[0], speed[1], REQUIRED);
    }

    // 자동(스케줄러): 30건 미만이거나 이미 학습 중이면 건너뜀
    public Optional<CookingStoreModelEntity> retrainIfDue(Long storeId, CookingDataSource source) {
        if (pending(storeId, source) < REQUIRED) {
            return Optional.empty();
        }
        String key = storeId + ":" + source;
        if (!running.add(key)) {
            return Optional.empty();
        }
        try {
            return Optional.of(run(storeId, source));
        } finally {
            running.remove(key);
        }
    }

    // 관리자 [매장 학습]: 기준(30건)은 같음. 모자라면 400, 학습 중이면 409
    public CookingStoreModelEntity retrainNow(Long storeId, CookingDataSource source) {
        String key = storeId + ":" + source;
        if (!running.add(key)) {
            throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_RUNNING);
        }
        try {
            return run(storeId, source);
        } finally {
            running.remove(key);
        }
    }

    private CookingStoreModelEntity run(Long storeId, CookingDataSource source) {
        double[] speed = CookingRetrainService.speedRange(source);
        List<Sample> recent = new ArrayList<>(sampleRepository.storeSamples(storeId, after(storeId, source),
                speed[0], speed[1], REQUIRED));
        if (recent.size() < REQUIRED) {
            throw new BusinessException(OwnerErrorCode.COOKING_STORE_RETRAIN_NOT_ENOUGH);
        }
        Collections.reverse(recent);   // 오래된 순: 앞쪽 학습, 뒤쪽 검증 (학습이 검증보다 앞선 주문만 봄)
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Sample s : recent) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("features", parse(s.getFeatures()));
            row.put("actual_minutes", s.getMinutes().doubleValue());   // 배속을 환산한 실제 조리시간
            rows.add(row);
        }
        int gate = Math.max(5, (int) Math.round(rows.size() * CookingRetrainService.GATE_RATIO));
        List<Map<String, Object>> train = rows.subList(0, rows.size() - gate);
        List<Map<String, Object>> check = rows.subList(rows.size() - gate, rows.size());
        LocalDateTime until = CookingRetrainService.time(recent.get(recent.size() - 1).getCookedAt());

        StoreCookingModelClient.TrainResult r = client.train(storeId, source.code(), train, check);
        CookingStoreModelEntity saved = writer.record(CookingStoreModelEntity.of(storeId, r.version(), source,
                r.baseVersion(), r.promoted(), train.size(), check.size(), until, scores(r.oldScores()),
                scores(r.newScores()), r.seconds(), LocalDateTime.now()));
        log.info("매장 조리 모델 학습 store={} source={} {} → {} {} MAE {} → {}", storeId, source, r.baseVersion(),
                r.version(), r.promoted() ? "교체" : "유지", r.oldScores().mae(), r.newScores().mae());
        return saved;
    }

    // 새 주문 예측: 이 매장에 ACTIVE 매장 모델이 있을 때만 ml-python 매장 예측. 없거나 실패하면 빈 값 → 공통 모델
    public Optional<StoreCookingModelClient.Prediction> predict(Long storeId, String source, Map<String, Object> features) {
        CookingDataSource from = "demo".equals(source) ? CookingDataSource.DEMO : CookingDataSource.REAL;
        try {
            Optional<CookingStoreModelEntity> active = storeModelRepository.active(storeId, from);
            if (active.isEmpty()) {
                return Optional.empty();
            }
            // 기록과 ml-python 모델이 같을 때만 (파일이 지워졌거나 다른 버전이면 매장 예측으로 보이지 않게)
            return client.predict(storeId, source, features)
                    .filter(p -> active.get().getVersion().equals(p.modelVersion()));
        } catch (RuntimeException e) {
            log.warn("매장 조리 예측 실패 store={} : {}", storeId, e.toString());
            return Optional.empty();
        }
    }

    private Optional<CookingStoreModelEntity> latest(Long storeId, CookingDataSource source) {
        List<CookingStoreModelEntity> found = storeModelRepository.latest(storeId, source, PageRequest.of(0, 1));
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    public List<CookingStoreModelEntity> history(Long storeId, CookingDataSource source, int size) {
        return storeModelRepository.latest(storeId, source, PageRequest.of(0, size));
    }

    // 다음 표본 시작: 이 매장·source 의 마지막 학습(교체·탈락 모두)에 쓴 마지막 완료 시각 → 같은 주문을 두 번 학습하지 않음
    private LocalDateTime after(Long storeId, CookingDataSource source) {
        return latest(storeId, source).map(CookingStoreModelEntity::getTrainedUntil).orElse(BEGINNING);
    }

    private Map<String, Object> parse(String json) {
        try {
            return jsonMapper.readValue(json, MAP);
        } catch (JacksonException e) {
            throw new IllegalStateException("조리 예측 입력(features) JSON 을 읽지 못했습니다.", e);
        }
    }

    private static CookingModelEntity.Scores scores(StoreCookingModelClient.Scores s) {
        return new CookingModelEntity.Scores(s.mae(), s.pinball(), s.coverage());
    }

    // pending: 마지막 학습 이후 유효 건수, active: 적용 중인 매장 모델(없으면 null), latest: 마지막 학습 기록(탈락 포함)
    public record State(Long storeId, CookingDataSource source, int pending, int required,
            CookingStoreModelEntity active, CookingStoreModelEntity latest, boolean training) {

        public boolean learned() {
            return active != null && active.getStatus() == CookingModelStatus.ACTIVE;
        }
    }
}
