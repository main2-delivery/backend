package com.main2.delivery.delivery.event;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.mq.MqNames;
import com.main2.delivery.core.event.OrderEvent;

import lombok.RequiredArgsConstructor;

// 배달 큐에서 조리 완료 이벤트 받기 (RabbitMQ, #57)
// 받는 처리는 REST 때와 같은 OrderEventHandler.handle() 하나
// handle()이 예외를 던지면 → 1초·2초 뒤 재시도 (총 3번) → 그래도 실패면 DLQ(ddip.delivery.order-events.dlq)
// 재시도 때 다시 처리되도록 handle()이 실패 시 처리 기록을 지움 (ProcessedEventRepository.unmark)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class OrderEventMqListener {

    private final OrderEventHandler orderEventHandler;

    @RabbitListener(queues = MqNames.DELIVERY_QUEUE)
    public void receive(OrderEvent event) {
        orderEventHandler.handle(event);
    }
}