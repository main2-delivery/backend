package com.main2.delivery.delivery.event;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.delivery.repository.ProcessedEventRepository;
import com.main2.delivery.delivery.service.DeliveryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 다른 서버에서 온 주문 이벤트 처리 (docs/internal-events.md)
// Sprint 2 초반: InternalOrderEventController가 호출 / MQ 전환(#57) 후: @RabbitListener가 같은 메서드 호출
// HTTP 객체에 의존하지 않음
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventHandler {

    private final ProcessedEventRepository processedEventRepository;
    private final DeliveryService deliveryService;

    public void handle(OrderEvent event) {
        log.info("주문 이벤트 수신 eventId={} type={} orderId={}",
                event.eventId(), event.eventType(), event.orderId());
        checkEvent(event);

        // 같은 eventId는 한 번만 처리 (REST 재시도, MQ 재전송 대비)
        if(!processedEventRepository.markProcessed(event.eventId())){
            log.info("이미 처리한 이벤트 eventId={}", event.eventId());
            return;
        }

        try{
            switch(event.eventType()){
                case ORDER_COOKED -> deliveryService.createWaiting(event.orderId());
                default -> log.warn("배달 서버가 처리하지 않는 이벤트 type={}", event.eventType());
            }
        } catch(RuntimeException e){
            // 처리에 실패했으면 기록을 지워 다시 보내게 처리되게 함
            processedEventRepository.unmark(event.eventId());
            throw e;
        }
    }

    private void checkEvent(OrderEvent event) {
        if (event.eventId() == null || event.eventId().isBlank() || event.eventType() == null
                || event.orderId() == null) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "eventId, eventType, orderId는 필수입니다.");
        }
    }
}
