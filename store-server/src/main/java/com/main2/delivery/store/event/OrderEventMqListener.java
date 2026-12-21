package com.main2.delivery.store.event;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.mq.MqNames;
import com.main2.delivery.store.service.order.OrderStockService;

import lombok.RequiredArgsConstructor;

// [목적] 매장 관리 주문 큐(order.accepted, order.canceled)에서 주문 이벤트 받기. 처리는 OrderStockService
//  정상 종료 → ack / 예외 → 1초·2초 뒤 재시도, 3번 다 실패하면 ddip.store.order-events.dlq
//  재시도해도 order_deduction 덕분에 두 번 빠지지 않음
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class OrderEventMqListener {
    private final OrderStockService orderStockService;

    @RabbitListener(queues = MqNames.STORE_QUEUE)
    public void onOrderEvent(OrderEventMessage event){
        orderStockService.handle(event);
    }
}
