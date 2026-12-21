package com.main2.delivery.delivery.client;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.mq.MqNames;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 배달 서버 → 주문 이벤트 교환기 (RabbitMQ, #57)
// 배정·출발·완료를 라우팅 키(delivery.assigned 등)로 보내면 delivery.* 를 구독한 고객·업주 큐로 감
// REST 때처럼 고객·업주에 따로 보낼 필요 없음 (한 번 발행 → 교환기가 나눠 줌)
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class RabbitOrderEventNotifier implements OrderEventNotifier {

    private final RabbitTemplate rabbitTemplate; // 공통 설정의 JSON 변환기를 자동으로 씀

    // 실패해도 예외를 던지지 않음 (배달 단계는 이미 커밋됨)
    @Override
    public void send(OrderEvent event) {
        try {
            rabbitTemplate.convertAndSend(MqNames.ORDER_EXCHANGE, event.eventType().routingKey(), event);
        } catch (AmqpException e) {
            log.warn("배달 이벤트 발행 실패 eventId={} type={} orderId={} : {}",
                    event.eventId(), event.eventType(), event.orderId(), e.getMessage());
        }
    }
}