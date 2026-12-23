package com.main2.delivery.owner.event;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.repository.order.ProcessedEventRepository;
import com.main2.delivery.owner.service.kitchen.NewOrderCookingFlow;
import com.main2.delivery.owner.service.order.OrderSseService;
import com.main2.delivery.owner.service.order.OwnerOrderService;
import com.main2.delivery.owner.service.settlement.SettlementRecorder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// 다른 서버에서 온 주문 이벤트 처리. 처리 내용은 여기에만 둔다
// Sprint 1: InternalOrderEventController가 호출 / Sprint 2(#57): @RabbitListener가 같은 메서드 호출
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventHandler {

    private final ProcessedEventRepository processedEventRepository;
    private final OwnerOrderService ownerOrderService;
    private final OrderSseService orderSseService;
    private final SettlementRecorder settlementRecorder;
    private final NewOrderCookingFlow newOrderCookingFlow;

    public void handle(OrderEvent event) {
        log.info("주문 이벤트 수신 eventId={} type={} orderId={} storeId={}",
                event.eventId(), event.eventType(), event.orderId(), event.storeId());
        checkEvent(event);

        // 같은 eventId 는 한 번만 처리 (REST 재시도·MQ 재전송 대비)
        if (!processedEventRepository.markProcessed(event.eventId())) {
            log.info("이미 처리한 이벤트 eventId={}", event.eventId());
            return;
        }

        // 처리 중 실패하면 기록을 지우고 예외를 다시 던짐 → MQ가 재시도할 때 다시 처리됨 (#106)
        try {
            switch (event.eventType()) {
                case ORDER_CREATED -> handleCreated(event);
                case ORDER_CANCELED -> handleCanceled(event);
                case DELIVERY_ASSIGNED, DELIVERY_STARTED -> handleDeliveryChanged(event);
                case DELIVERY_COMPLETED -> handleDeliveryCompleted(event);
                default -> log.warn("업주 서버가 처리하지 않는 이벤트 type={}", event.eventType());
            }
        } catch (RuntimeException e) {
            processedEventRepository.unmark(event.eventId());
            throw e;
        }
    }

    // 새 주문: 주문서를 그 가게 화면에 new-order 로 바로 보내고,
    // 조리 시간 예측 → 추천 시간이 붙은 주문서를 한 번 더 보냄(화면은 같은 주문을 덮어씀) → 모드에 따라 자동 접수·거절 예약 (DUDU-118·119)
    // 예측·예약이 실패해도 예외를 던지지 않음 → 새 주문 알림은 그대로 (MQ 재시도 대상 아님)
    private void handleCreated(OrderEvent event) {
        OwnerOrderResponseDto card = ownerOrderService.getOrderCard(event.orderId());
        if (card == null) {
            log.warn("새 주문을 찾을 수 없음 orderId={}", event.orderId());
            return;
        }
        orderSseService.push(event.storeId(), "new-order", card);
        try {
            newOrderCookingFlow.handle(event.orderId(), event.storeId());
        } catch (RuntimeException e) {
            log.warn("조리 시간 예측·자동 처리 예약 실패 orderId={} : {}", event.orderId(), e.toString());
        }
    }

    // 접수 전 취소: 화면에서 주문을 내리도록 order-status(CANCELED) 로 보냄
    private void handleCanceled(OrderEvent event) {
        orderSseService.push(event.storeId(), "order-status", OrderStatusResponseDto.builder()
                .orderId(event.orderId())
                .status(event.status().name())
                .reason((String) event.payload().get("reason"))
                .build());
    }

    // 배달 단계 변경 (배달 서버, #101): 주문판 카드 상태를 바꾸도록 order-status 로 보냄
    // 로봇 이름 등 배달 정보 표시는 주문판 배달 상태(#100)에서 확장
    private void handleDeliveryChanged(OrderEvent event){
        orderSseService.push(event.storeId(), "order-status", OrderStatusResponseDto.builder()
                .orderId(event.orderId())
                .status(event.status().name())
                .build());
    }

    // 배달 완료 (DUDU-114): 주문판 카드 갱신 + 정산 원장 한 줄 저장
    // 정산 저장이 실패하면 예외가 위로 올라가 처리 기록이 지워지고, MQ 재시도 때 다시 저장함
    private void handleDeliveryCompleted(OrderEvent event) {
        handleDeliveryChanged(event);
        settlementRecorder.record(event.orderId());
    }

    private void checkEvent(OrderEvent event) {
        if (event.eventId() == null || event.eventId().isBlank() || event.eventType() == null
                || event.orderId() == null || event.storeId() == null || event.status() == null) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "eventId, eventType, orderId, storeId, status는 필수입니다.");
        }
    }
}
