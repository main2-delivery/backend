package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.client.CookingMlClient;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingFeatures;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingInput;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 새 주문 조리 시간 예측 (DUDU-118): 입력 13개 → ml-python → 실패하면 가게 통계 → cooking_prediction 저장
// 트랜잭션 없음: 입력 계산(읽기)·저장(쓰기)만 각각 짧게 열고, 그 사이 ml-python 호출은 DB 연결을 잡지 않음
// 어떤 경우에도 예외를 밖으로 던지지 않음 → 예측이 안 돼도 새 주문 알림·접수는 그대로
@Slf4j
@Service
@RequiredArgsConstructor
public class CookingPredictionService {

    static final double STATS_P50_PER_COOKING = 3.5;
    static final double STATS_P75_PER_COOKING = 4.0;
    // AI 모델이 학습 때 본 조리 중 주문 수 상한 (모델 분기 기준값이 7.5까지) → 넘으면 예측이 더 오르지 않음
    static final int MODEL_MAX_COOKING = 8;

    private final CookingFeatureCalculator featureCalculator;
    private final CookingMlClient mlClient;
    private final CookingRecordWriter recordWriter;
    private final SimulationSpeed simulationSpeed;

    // 접수 대기(PENDING) 주문만 예측. 없는 주문·이미 처리된 주문·카테고리 없는 가게 → 빈 값
    public Optional<CookingPredictionEntity> predict(Long orderId) {
        try {
            Optional<CookingInput> loaded = featureCalculator.load(orderId);
            if (loaded.isEmpty() || loaded.get().status() != OrderStatus.PENDING || loaded.get().features() == null) {
                return Optional.empty();
            }
            CookingInput input = loaded.get();
            CookingRequestMode mode = CookingRequestMode.of(recordWriter.mode(input.storeId()));
            return Optional.of(predictAndSave(input, mode));
        } catch (RuntimeException e) {
            log.warn("조리 시간 예측 실패 orderId={} : {}", orderId, e.toString());
            return Optional.empty();
        }
    }

    private CookingPredictionEntity predictAndSave(CookingInput input, CookingRequestMode mode) {
        CookingFeatures f = input.features();
        String source = simulationSpeed.speed() > 1 ? "demo" : "real";   // 배속 시연 주문은 실제 주문과 보정 이력을 섞지 않음
        String mlMode = mode == CookingRequestMode.BUSY ? "busy" : "normal";   // 자동 접수 모드도 P50 기준이라 normal
        LocalDateTime now = LocalDateTime.now();

        Optional<CookingMlClient.Prediction> ml = mlClient.predict(input.orderId(), input.storeId(), mlMode, source, f.features())
                .filter(p -> p.p50() != null && p.p75() != null);
        if (ml.isPresent()) {
            // 판정·추천 분은 모드 3개 규칙에 맞게 서버가 다시 정함 (ml-python 은 normal/busy 두 가지만 앎)
            CookingMlClient.Prediction p = ml.get();
            double[] v = beyondTraining(f.cookingOrderCount(), p.p50(), Math.max(p.p50(), p.p75()));
            CookingPolicy.Result result = CookingPolicy.decide(mode, f.cookingOrderCount(), v[0], v[1]);
            return recordWriter.savePrediction(input.orderId(), input.storeId(), mode, CookingPredictionSource.MODEL,
                    p.modelVersion(), round2(v[0]), round2(v[1]), result.displayMinutes(), result.decision(), f.features(), now);
        }

        // ml-python 실패 → 가게 최근 30건(없으면 카테고리) 중앙값·75% + 밀린 주문만큼 더해 같은 규칙 판정
        // 조리 중 1건마다 P50 +3.5분, P75 +4분 (학습 데이터: 조리 중 0건 중앙값 16.6분 → 4건 29.9분)
        int cooking = f.cookingOrderCount();
        double[] stats = statsEstimate(f, cooking);
        double p50 = stats[0];
        double p75 = stats[1];
        CookingPolicy.Result result = CookingPolicy.decide(mode, cooking, p50, p75);
        return recordWriter.savePrediction(input.orderId(), input.storeId(), mode, CookingPredictionSource.STATS,
                null, round2(p50), round2(p75), result.displayMinutes(), result.decision(), f.features(), now);
    }

    // ml-python 없이 가게 통계로 계산한 {P50, P75}. 관리자 시뮬레이터(CookingSimulationService)도 같은 식을 씀
    static double[] statsEstimate(CookingFeatures f, int cooking) {
        double p50 = f.storeMedian() + STATS_P50_PER_COOKING * cooking;
        return new double[] {p50, Math.max(p50, f.storeP75() + STATS_P75_PER_COOKING * cooking)};
    }

    // 조리 중 주문이 학습 범위(8건)를 넘으면 넘는 1건마다 통계식과 같은 계수만큼 더한 {P50, P75}
    // 예: 모델 25.6분 / 조리 중 12건 → 25.6 + 3.5 × 4 = 39.6분. 관리자 시뮬레이터도 같은 식을 씀
    static double[] beyondTraining(int cooking, double p50, double p75) {
        int extra = Math.max(0, cooking - MODEL_MAX_COOKING);
        double a = p50 + STATS_P50_PER_COOKING * extra;
        return new double[] {a, Math.max(a, p75 + STATS_P75_PER_COOKING * extra)};
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
