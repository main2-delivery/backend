package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.CookingAcceptKind;
import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.StoreKitchenEntity;
import com.main2.delivery.owner.repository.kitchen.CookingPredictionRepository;
import com.main2.delivery.owner.repository.kitchen.StoreKitchenRepository;

import lombok.RequiredArgsConstructor;

// cooking_prediction·store_kitchen 저장 (DUDU-118). ml-python 호출과 분리해 짧은 트랜잭션으로만 씀
@Component
@RequiredArgsConstructor
public class CookingRecordWriter {

    private final CookingPredictionRepository predictions;
    private final StoreKitchenRepository kitchens;

    // 가게 주방 모드 (store_kitchen 행이 없으면 기본)
    @Transactional(readOnly = true)
    public KitchenMode mode(Long storeId) {
        return kitchens.findById(storeId).map(StoreKitchenEntity::getKitchenMode).orElse(KitchenMode.MANUAL);
    }

    @Transactional(readOnly = true)
    public Optional<CookingPredictionEntity> prediction(Long orderId) {
        return predictions.findById(orderId);
    }

    // 점주가 팝업을 건드림 → 자동 접수·거절 예약 멈춤 (DUDU-119). 예측 기록이 없으면 멈출 예약도 없음
    @Transactional
    public void holdAuto(Long orderId, LocalDateTime now) {
        predictions.findById(orderId).ifPresent(p -> p.holdAuto(now));
    }

    // 예측 저장. 이미 행이 있으면 접수 전일 때만 새 값으로 바꿈 (접수 뒤 → 기존 기록 그대로 돌려줌)
    @Transactional
    public CookingPredictionEntity savePrediction(Long orderId, Long storeId, CookingRequestMode mode,
            CookingPredictionSource source, String modelVersion, Double p50, Double p75, int displayMinutes,
            CookingDecision decision, Map<String, Object> features, LocalDateTime predictedAt) {
        Optional<CookingPredictionEntity> found = predictions.findById(orderId);
        if (found.isPresent()) {
            found.get().updatePrediction(mode, source, modelVersion, p50, p75, displayMinutes, decision, features, predictedAt);
            return found.get();
        }
        // 직접 정한 PK 라 save 는 merge → 돌려받은 객체를 써야 함
        return predictions.save(CookingPredictionEntity.predicted(orderId, storeId, mode, source, modelVersion,
                p50, p75, displayMinutes, decision, features, predictedAt));
    }

    // 접수 기록. 주문 상태 변경과 같은 트랜잭션에서 부름 (접수가 롤백되면 기록도 롤백)
    // 예측 행이 없으면(ml·통계 모두 없음) 배속만이라도 남김
    @Transactional
    public void recordAccept(Long orderId, Long storeId, CookingAcceptKind kind, int promisedMinutes,
            double simSpeed, LocalDateTime acceptedAt) {
        Optional<CookingPredictionEntity> found = predictions.findById(orderId);
        if (found.isPresent()) {
            if (!found.get().isAccepted()) {
                found.get().accept(kind, promisedMinutes, simSpeed, acceptedAt);
            }
            return;
        }
        predictions.save(CookingPredictionEntity.acceptedWithoutPrediction(orderId, storeId, kind, promisedMinutes,
                simSpeed, acceptedAt));
    }
}
