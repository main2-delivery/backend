package com.main2.delivery.delivery.client;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;

import lombok.extern.slf4j.Slf4j;

// 배달 서버 → 고객·업주 서버 배달 이벤트 (지금: REST / #57: RabbitMQ 구현체로 교체)
// 고객 서버는 추적 화면(order-status), 업주 서버는 주문판에 반영
@Slf4j
@Component
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "false", matchIfMissing = true)
public class RestOrderEventNotifier implements OrderEventNotifier {

    private final RestClient customerClient;
    private final RestClient ownerClient;

    public RestOrderEventNotifier(RestClient.Builder builder,
            @Value("${internal.customer-base-url}") String customerBaseUrl,
            @Value("${internal.owner-base-url}") String ownerBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        this.customerClient = build(builder.clone(), customerBaseUrl, apiKey);
        this.ownerClient = build(builder.clone(), ownerBaseUrl, apiKey);
    }

    // 한쪽이 실패해도 다른 쪽은 보냄. 예외는 던지지 않음 (배달 단계는 이미 커밋됨)
    @Override 
    public void send(OrderEvent event){
        post(customerClient, "고객", event);
        post(ownerClient, "업주", event);
    }

    private void post(RestClient client, String target, OrderEvent event){
        try{
            client.post()
                    .uri("/internal/order-events")
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch(Exception e) {
            log.warn("{} 서버 이벤트 전송 실패 eventId={} type={} orderId={} : {}",
                    target, event.eventId(), event.eventType(), event.orderId(), e.getMessage());
        }
    }

    private RestClient build(RestClient.Builder builder, String baseUrl, String apiKey){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        return builder
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

}
