package com.main2.delivery.owner.client;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;
import com.main2.delivery.core.event.OrderEventType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

// 업주 서버 → 고객·배달 서버 주문 이벤트 (REST). MQ를 끈 경우에만 사용 (#106)
@Slf4j
@Component
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "false", matchIfMissing = true)
public class RestOrderEventNotifier implements OrderEventNotifier {

    private final RestClient restClient;
    private final RestClient deliveryClient;

    public RestOrderEventNotifier(RestClient.Builder builder,
            @Value("${internal.customer-base-url}") String customerBaseUrl,
            @Value("${internal.delivery-base-url}") String deliveryBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        this.restClient = build(builder.clone(), customerBaseUrl, apiKey);
        this.deliveryClient = build(builder.clone(), deliveryBaseUrl, apiKey);
    }

    // 실패해도 예외를 던지지 않음 (접수·거절·조리 완료는 이미 커밋됨)
    @Override
    public void send(OrderEvent event) {
        post(restClient, "고객", event);
        if(event.eventType() == OrderEventType.ORDER_COOKED){
            post(deliveryClient, "배달", event);
        }
    }

    private void post(RestClient client, String target, OrderEvent event){
        try{
            client.post()
                    .uri("/internal/order-events")
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        }catch(Exception e){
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
