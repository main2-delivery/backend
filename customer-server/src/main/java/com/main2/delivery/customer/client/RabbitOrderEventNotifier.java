package com.main2.delivery.customer.client;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;
import com.main2.delivery.common.mq.MqNames;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 고객 서버 -> 주문 이벤트 교환기 (RabbitMQ)
// 받는 서버를 몰라도 된다: 라우팅 키(order.created 등)만 붙이면 바인딩된 큐(업주-매장)로 감
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class RabbitOrderEventNotifier implements OrderEventNotifier{
    private final RabbitTemplate rabbitTemplate;    // 공통 설정의 JSON 변환기를 자동으로 씀

    // 실패해도 예외를 던지지 않음 (주문/취소는 이미 커밋됨). 유실은 아웃박스에서 막을 예정
    @Override
    public void send(OrderEvent event){
        try{
            rabbitTemplate.convertAndSend(MqNames.ORDER_EXCHANGE, event.eventType().routingKey(), event);
        }catch(AmqpException e){
            log.warn("주문 이벤트 발행 실패 eventId={} type={} orderId={} : {}", event.eventId(), event.eventType(), event.orderId(), e.getMessage());
        }
    }
}
