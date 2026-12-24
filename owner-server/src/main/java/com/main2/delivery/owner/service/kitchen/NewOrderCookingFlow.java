package com.main2.delivery.owner.service.kitchen;

import java.time.Instant;
import java.time.LocalDateTime;

import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.service.order.OrderSseService;
import com.main2.delivery.owner.service.order.OwnerOrderService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 접수 대기 주문 한 건 처리 (DUDU-118·119): 조리 시간 예측 → 주문판에 추천 붙은 주문서 → 자동 접수·거절 예약 (규칙은 AutoAction)
//   예약 시간 동안 점주는 팝업에서 바로 접수·거절하거나, 팝업을 건드려 예약을 멈출 수 있음(auto-hold)
//   실행 때 예측 기록·주방 모드를 다시 읽어 예약 때와 같을 때만 처리 (모드 바뀜·멈춤·이미 처리 → 건너뜀)
//   자동 접수 직전 조리 중 건수를 다시 셈 → 대기 5초 사이 10건이 차면 바쁨 모드는 자동 거절, 자동 접수 모드는 점주에게 넘김
// 예약은 서버 메모리 → 서버가 재시작되면 AutoActionRecovery 가 저장된 예측으로 다시 예약 (너무 늦은 건 점주가 직접 처리)
// 새 주문 이벤트(OrderEventHandler)와 주방 모드를 바꿀 때(KitchenModeService) 둘 다 이걸 부름
@Slf4j
@Component
@RequiredArgsConstructor
public class NewOrderCookingFlow {

    private final CookingPredictionService predictionService;
    private final CookingRecordWriter recordWriter;
    private final CookingFeatureCalculator featureCalculator;
    private final OwnerOrderService ownerOrderService;
    private final OrderSseService orderSseService;
    private final TaskScheduler taskScheduler;
    private final AutoAction autoAction;

    // 자동 처리를 예약했으면 true. 화면은 같은 주문번호의 new-order 를 받으면 덮어씀 (autoActionAt 으로 카운트다운)
    public boolean handle(Long orderId, Long storeId) {
        CookingPredictionEntity prediction = predictionService.predict(orderId).orElse(null);
        OwnerOrderResponseDto card = ownerOrderService.getOrderCard(orderId);
        if (card != null) {
            orderSseService.push(storeId, "new-order", card);
        }
        AutoAction.Plan plan = autoAction.plan(prediction);
        if (plan == null) {
            return false;
        }
        taskScheduler.schedule(() -> run(orderId, storeId, plan.kind()), Instant.now().plus(plan.delay()));
        log.info("자동 {} 예약 orderId={} minutes={} after={}", plan.kind(), orderId, plan.minutes(), plan.delay());
        return true;
    }

    // 서버 재시작 후 다시 예약 (AutoActionRecovery). 저장된 예측 그대로라 점주가 본 추천 분과 같음
    void schedule(Long orderId, Long storeId, AutoAction.Kind kind, Instant at) {
        taskScheduler.schedule(() -> run(orderId, storeId, kind), at);
    }

    // 너무 늦은 예약: 자동 처리 대신 멈춤(auto-hold)으로 바꾸고 주문서를 다시 보냄 → 팝업이 직접 처리로 바뀜
    void handOver(Long orderId, Long storeId) {
        recordWriter.holdAuto(orderId, LocalDateTime.now());
        OwnerOrderResponseDto card = ownerOrderService.getOrderCard(orderId);
        if (card != null) {
            orderSseService.push(storeId, "new-order", card);
        }
    }

    // 예약 실행. 접수·거절되면 OrderEventListener 가 order-status 를 보내 화면이 갱신됨
    void run(Long orderId, Long storeId, AutoAction.Kind kind) {
        try {
            CookingPredictionEntity now = recordWriter.prediction(orderId).orElse(null);
            CookingRequestMode mode = CookingRequestMode.of(recordWriter.mode(storeId));
            if (now == null || AutoAction.kindOf(now) != kind || now.getRequestMode() != mode) {
                log.info("자동 {} 건너뜀 (모드 바뀜·점주가 멈춤·이미 처리) orderId={}", kind, orderId);
                return;
            }
            if (kind == AutoAction.Kind.ACCEPT && CookingPolicy.full(featureCalculator.cookingNow(storeId, orderId))) {
                // 판정은 주문이 들어온 순간, 접수는 5초 뒤 → 그사이 먼저 온 주문이 접수돼 10건이 찼을 수 있음
                if (mode == CookingRequestMode.BUSY) {
                    ownerOrderService.autoReject(orderId)
                            .ifPresent(r -> log.info("바쁨 모드 자동 거절 (대기 중 조리 10건 참) orderId={}", orderId));
                } else {
                    handOver(orderId, storeId);
                    log.info("자동 접수 대신 점주에게 넘김 (대기 중 조리 10건 참) orderId={}", orderId);
                }
                return;
            }
            if (kind == AutoAction.Kind.ACCEPT) {
                ownerOrderService.autoAccept(orderId, now.getDisplayMinutes())
                        .ifPresent(r -> log.info("자동 접수 orderId={} minutes={}", orderId, now.getDisplayMinutes()));
            } else {
                ownerOrderService.autoReject(orderId)
                        .ifPresent(r -> log.info("바쁨 모드 자동 거절 (주문 폭주) orderId={}", orderId));
            }
        } catch (RuntimeException e) {
            log.warn("자동 {} 실패 orderId={} : {}", kind, orderId, e.toString());
        }
    }
}
