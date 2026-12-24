package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.LongFunction;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.client.CookingMlClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreRepository;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingFeatures;

// 관리자 [시연 데이터로 재학습] (DUDU-116): 시연 모델을 가짜 완료 주문 30건으로 실제로 재학습 (실제 모델·주문은 안 건드림)
//   가짜 완료 = 점주가 있는 가게 몇 곳의 지금 입력 13개 (조리 중 0~8건 등은 무작위, 학습 범위 안)
//   정답(실제 조리 분) = 지금 시연 모델 P50 + 가게 차이(shift) + 잡음
//   잡음: 정규분포, 원본 모델 테스트 MAE 3.7626분과 같은 크기 (σ = 3.7626 ÷ √(2/π) ≈ 4.72)
//   → 시간순 앞 70% 학습, 뒤 30% 검증 → 교체 조건 통과하면 시연 모델 교체 → cooking_model 에 기록 (다른 재학습과 같음)
// 발표 뒤: 시뮬레이터 완료 주문을 저장해서 시연 카운터를 채우는 방식으로 바꿀 예정 (수정안 dudu-116_수정안_시연데이터로_재학습카운터)
@Service
public class CookingDemoRetrainService {

    static final int COUNT = 30;
    static final int STORES = 5;
    static final double NOISE_SD = 3.7626 / Math.sqrt(2 / Math.PI);
    static final double MIN_SHIFT = -10;
    static final double MAX_SHIFT = 15;
    private static final Long SAMPLE_ORDER_ID = 1L;

    private final StoreRepository storeRepository;
    private final CookingFeatureCalculator featureCalculator;
    private final CookingMlClient mlClient;
    private final CookingRetrainService retrainService;
    private final LongFunction<Random> randomOf;

    @Autowired
    public CookingDemoRetrainService(StoreRepository storeRepository, CookingFeatureCalculator featureCalculator,
            CookingMlClient mlClient, CookingRetrainService retrainService) {
        this(storeRepository, featureCalculator, mlClient, retrainService, Random::new);
    }

    CookingDemoRetrainService(StoreRepository storeRepository, CookingFeatureCalculator featureCalculator,
            CookingMlClient mlClient, CookingRetrainService retrainService, LongFunction<Random> randomOf) {
        this.storeRepository = storeRepository;
        this.featureCalculator = featureCalculator;
        this.mlClient = mlClient;
        this.retrainService = retrainService;
        this.randomOf = randomOf;
    }

    public CookingModelEntity retrain(double shift) {
        if (!(shift >= MIN_SHIFT && shift <= MAX_SHIFT)) {
            throw new BusinessException(OwnerErrorCode.COOKING_DEMO_INVALID_SHIFT);
        }
        return retrainService.retrainWith(CookingDataSource.DEMO, samples(shift, randomOf.apply(System.nanoTime())),
                LocalDateTime.now());
    }

    // 가짜 완료 주문 COUNT 건 {features, actual_minutes}
    List<Map<String, Object>> samples(double shift, Random random) {
        List<StoreEntity> stores = new ArrayList<>(storeRepository.owned());
        Collections.shuffle(stores, random);
        LocalDateTime now = LocalDateTime.now();
        List<Base> bases = new ArrayList<>();
        for (StoreEntity store : stores) {
            featureCalculator.simulate(store, 1 + random.nextInt(3), now).ifPresent(f -> bases.add(new Base(store.getId(), f)));
            if (bases.size() == STORES) {
                break;
            }
        }
        if (bases.isEmpty()) {
            throw new BusinessException(OwnerErrorCode.COOKING_SIMULATION_NO_CATEGORY);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < COUNT; i++) {
            Base base = bases.get(i % bases.size());
            Map<String, Object> f = new LinkedHashMap<>(base.features().features());
            int cooking = random.nextInt(9);
            f.put("cooking_order_count", cooking);
            f.put("pending_order_count", random.nextInt(4));
            f.put("recent_order_count_10m", (double) Math.min(6, cooking + random.nextInt(2)));
            double p50 = mlClient.predict(SAMPLE_ORDER_ID, base.storeId(), "normal", "demo", f)
                    .map(CookingMlClient.Prediction::p50)
                    .orElseThrow(() -> new BusinessException(OwnerErrorCode.COOKING_RETRAIN_FAILED));
            double actual = Math.max(1, p50 + shift + random.nextGaussian() * NOISE_SD);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("features", f);
            row.put("actual_minutes", Math.round(actual * 100) / 100.0);
            rows.add(row);
        }
        return rows;
    }

    private record Base(Long storeId, CookingFeatures features) {
    }
}
