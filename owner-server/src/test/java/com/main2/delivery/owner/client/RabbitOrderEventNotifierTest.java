package com.main2.delivery.owner.client;

import com.main2.delivery.common.mq.MqNames;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.net.ConnectException;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

// 업주 서버가 접수·거절·조리 완료를 알맞은 라우팅 키로 교환기에 발행하는지 확인 (#106)
@ExtendWith(MockitoExtension.class)
class RabbitOrderEventNotifierTest {

    @Mock RabbitTemplate rabbitTemplate;
    @InjectMocks RabbitOrderEventNotifier notifier;

    private OrderEvent event(OrderEventType type, OrderStatus status, Map<String, Object> payload) {
        return new OrderEvent("e-1", type, Instant.now(), 10L, 20L, 30L, status, payload);
    }

    @Test
    @DisplayName("접수는 order.accepted 키로 발행한다 (고객·매장 큐로 감)")
    void accepted() {
        OrderEvent event = event(OrderEventType.ORDER_ACCEPTED, OrderStatus.ACCEPTED, Map.of("cookingMinutes", 20));

        notifier.send(event);

        verify(rabbitTemplate).convertAndSend(MqNames.ORDER_EXCHANGE, "order.accepted", event);
    }

    @Test
    @DisplayName("거절은 order.rejected 키로 발행한다")
    void rejected() {
        OrderEvent event = event(OrderEventType.ORDER_REJECTED, OrderStatus.REJECTED, Map.of("reason", "재료 소진"));

        notifier.send(event);

        verify(rabbitTemplate).convertAndSend(MqNames.ORDER_EXCHANGE, "order.rejected", event);
    }

    @Test
    @DisplayName("조리 완료는 order.cooked 키로 한 번만 발행한다 (고객·배달 큐는 교환기가 나눔)")
    void cooked() {
        OrderEvent event = event(OrderEventType.ORDER_COOKED, OrderStatus.COOKED, Map.of());

        notifier.send(event);

        verify(rabbitTemplate).convertAndSend(MqNames.ORDER_EXCHANGE, "order.cooked", event);
    }

    @Test
    @DisplayName("RabbitMQ에 연결이 안 돼도 예외를 던지지 않는다 (상태 변경은 이미 커밋됨)")
    void failureDoesNotThrow() {
        OrderEvent event = event(OrderEventType.ORDER_ACCEPTED, OrderStatus.ACCEPTED, Map.of());
        doThrow(new AmqpConnectException(new ConnectException("연결 거부")))
                .when(rabbitTemplate).convertAndSend(eq(MqNames.ORDER_EXCHANGE), anyString(), any(Object.class));

        assertThatCode(() -> notifier.send(event)).doesNotThrowAnyException();
    }
}
