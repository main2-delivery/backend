package com.main2.delivery.owner.dto.kitchen;

import java.time.LocalDateTime;
import java.util.List;

import com.main2.delivery.core.entity.CookingStoreModelEntity;
import com.main2.delivery.owner.service.kitchen.StoreCookingLearningService;

// 관리자 조리 시간 시뮬레이터 (DUDU-116): 조리 중 주문이 0~20건일 때 같은 주문의 예측·판정
// source: MODEL(ml-python) / STATS(ml-python 실패 → 가게 통계), autoLimit·concurrentLimit: 바쁨 모드 자동 거절 기준선
// dataSource: real / demo, store: 이 매장의 매장별 학습 상태 (DUDU-116 매장별 학습)
public record CookingSimulationResponseDto(Long storeId, String storeName, String mode, int menuCount,
        String modelVersion, long elapsedMillis, int autoLimit, int concurrentLimit, List<Point> points,
        String dataSource, StoreLearning store) {

    public CookingSimulationResponseDto(Long storeId, String storeName, String mode, int menuCount, String modelVersion,
            long elapsedMillis, int autoLimit, int concurrentLimit, List<Point> points) {
        this(storeId, storeName, mode, menuCount, modelVersion, elapsedMillis, autoLimit, concurrentLimit, points, null, null);
    }

    // learned: 매장 모델로 예측했는지 (적용 기록이 있어도 ml-python 이 응답하지 않으면 false)
    public record Point(int cookingOrderCount, double p50, double p75, int displayMinutes, String decision, String source,
            boolean learned) {

        public Point(int cookingOrderCount, double p50, double p75, int displayMinutes, String decision, String source) {
            this(cookingOrderCount, p50, p75, displayMinutes, decision, source, false);
        }
    }

    public record StoreOption(Long storeId, String storeName, String category) {
    }

    // pending: 마지막 매장 학습 이후 유효 건수, required: 30, active·latest: 적용 중 모델·마지막 학습 기록 (없으면 null)
    public record StoreLearning(int pending, int required, Model active, Model latest, boolean training) {

        public static StoreLearning of(StoreCookingLearningService.State s) {
            if (s == null) {
                return null;
            }
            return new StoreLearning(s.pending(), s.required(), Model.of(s.active()), Model.of(s.latest()), s.training());
        }
    }

    public record Model(String version, String baseVersion, String status, int trainCount, int gateCount,
            double oldMae, double newMae, double oldPinball, double newPinball, double oldCoverage, double newCoverage,
            double trainSeconds, LocalDateTime createdAt, LocalDateTime activatedAt) {

        static Model of(CookingStoreModelEntity m) {
            return m == null ? null : new Model(m.getVersion(), m.getBaseVersion(), m.getStatus().name(), m.getTrainCount(),
                    m.getGateCount(), m.getOldMae(), m.getNewMae(), m.getOldPinball(), m.getNewPinball(),
                    m.getOldCoverage(), m.getNewCoverage(), m.getTrainSeconds(), m.getCreatedAt(), m.getActivatedAt());
        }
    }
}
