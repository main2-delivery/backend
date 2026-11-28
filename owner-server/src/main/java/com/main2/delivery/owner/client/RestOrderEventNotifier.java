package com.main2.delivery.owner.client;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

// 업주 서버 → 고객 서버 주문 이벤트 (Sprint 1: REST / Sprint 2(#57): RabbitMQ 구현체로 교체)
@Slf4j
@Component
public class RestOrderEventNotifier implements OrderEventNotifier {

    private final RestClient restClient;

    public RestOrderEventNotifier(RestClient.Builder builder,
                                  @Value("${internal.customer-base-url}") String customerBaseUrl,
                                  @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = builder
                .baseUrl(customerBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    // 실패해도 예외를 던지지 않음 (접수·거절·조리 완료는 이미 커밋됨)
    @Override
    public void send(OrderEvent event) {
        try {
            restClient.post()
                    .uri("/internal/order-events")
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("고객 서버 이벤트 전송 실패 eventId={} type={} orderId={} : {}",
                    event.eventId(), event.eventType(), event.orderId(), e.getMessage());
        }
    }
}
