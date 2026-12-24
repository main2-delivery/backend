package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.client.CookingMlClient;
import com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto;
import com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto.Point;
import com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto.StoreOption;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreRepository;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingFeatures;

import lombok.RequiredArgsConstructor;

// 관리자 조리 시간 시뮬레이터 (DUDU-116): "주방이 바빠지면 예측·판정이 어떻게 바뀌나"를 한 번에 보여 줌
//   가게의 지금 통계로 메뉴 menuCount 개 주문의 입력 13개를 만들고, 조리 중 주문 수만 0~20건으로 바꿔 예측
//   예측은 새 주문과 같은 경로(ml-python → 실패하면 가게 통계), 판정도 같은 규칙(CookingPolicy)
//   주문·예측 기록을 만들지 않음 (ml-python 예측도 읽기만 함) → 시연 중 여러 번 눌러도 데이터가 안 바뀜
@Service
@RequiredArgsConstructor
public class CookingSimulationService {

    static final int MAX_COOKING = 20;   // 학습 범위(8건) 밖 보정까지 보이게, 60분 초과(점주 확인)는 18건쯤부터
    private static final Long SIMULATION_ORDER_ID = 1L;   // ml-python 요청 형식(양수)만 맞춤. 저장하지 않음

    private final StoreRepository storeRepository;
    private final CookingFeatureCalculator featureCalculator;
    private final CookingMlClient mlClient;
    private final SimulationSpeed simulationSpeed;

    public List<StoreOption> stores() {
        return storeRepository.owned().stream()
                .map(s -> new StoreOption(s.getId(), s.getStoreName(), s.getCategory().getCategoryName()))
                .toList();
    }

    public CookingSimulationResponseDto simulate(Long storeId, KitchenMode kitchenMode, int menuCount) {
        StoreEntity store = storeRepository.findById(storeId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_NOT_FOUND));
        CookingFeatures base = featureCalculator.simulate(store, menuCount, LocalDateTime.now())
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.COOKING_SIMULATION_NO_CATEGORY));
        CookingRequestMode mode = CookingRequestMode.of(kitchenMode);
        String source = simulationSpeed.speed() > 1 ? "demo" : "real";
        String mlMode = mode == CookingRequestMode.BUSY ? "busy" : "normal";

        long start = System.nanoTime();
        List<Point> points = new ArrayList<>();
        String modelVersion = null;
        boolean mlAlive = true;   // 한 번 실패하면 나머지는 통계로 (ml-python 이 꺼졌을 때 21번 기다리지 않게)
        for (int cooking = 0; cooking <= MAX_COOKING; cooking++) {
            Map<String, Object> features = new LinkedHashMap<>(base.features());
            features.put("cooking_order_count", cooking);
            Optional<CookingMlClient.Prediction> ml = mlAlive
                    ? mlClient.predict(SIMULATION_ORDER_ID, storeId, mlMode, source, features)
                            .filter(p -> p.p50() != null && p.p75() != null)
                    : Optional.empty();
            mlAlive = ml.isPresent();
            double p50;
            double p75;
            CookingPredictionSource from;
            if (ml.isPresent()) {
                double[] v = CookingPredictionService.beyondTraining(cooking, ml.get().p50(),
                        Math.max(ml.get().p50(), ml.get().p75()));
                p50 = v[0];
                p75 = v[1];
                modelVersion = ml.get().modelVersion();
                from = CookingPredictionSource.MODEL;
            } else {
                double[] stats = CookingPredictionService.statsEstimate(base, cooking);
                p50 = stats[0];
                p75 = stats[1];
                from = CookingPredictionSource.STATS;
            }
            CookingPolicy.Result result = CookingPolicy.decide(mode, cooking, p50, p75);
            points.add(new Point(cooking, round1(p50), round1(p75), result.displayMinutes(), result.decision().name(), from.name()));
        }
        long elapsed = (System.nanoTime() - start) / 1_000_000;
        return new CookingSimulationResponseDto(storeId, store.getStoreName(), kitchenMode.name(), menuCount, modelVersion,
                elapsed, (int) CookingPolicy.AUTO_LIMIT, CookingPolicy.CONCURRENT_LIMIT, points);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
