package com.main2.delivery.customer.client;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;

import lombok.extern.slf4j.Slf4j;

// 고객 서버 → 업주 서버 주문 이벤트 (REST). MQ를 끈 경우에만 사용
@Slf4j 
@Component 
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "false", matchIfMissing = true)
public class RestOrderEventNotifier implements OrderEventNotifier{
    private final RestClient restClient;

    public RestOrderEventNotifier(
            RestClient.Builder builder,     // 스프링이 만든 빌더 -> 날짜(Instant) 직렬화 설정이 서버와 같음
            @Value("${internal.owner-base-url}") String ownerBaseUrl,
            @Value("${internal.api-key}") String apiKey){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));   // 업주 서버가 죽어 있어도 오래 기다리지 않게
        factory.setReadTimeout(Duration.ofSeconds(2));
        if (ownerBaseUrl.contains("localhost")) {
            log.warn("내부 이벤트 주소가 localhost입니다. 배포 서버라면 OWNER_BASE_URL 을 확인하세요. owner={}", ownerBaseUrl);
        }
        this.restClient = builder
                .baseUrl(ownerBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    // 실패해도 예외를 던지지 않음 (주문/취소는 이미 커밋됨)
    @Override 
    public void send(OrderEvent event){
        try{
            restClient.post()
                    .uri("/internal/order-events")
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        }catch(Exception e){
            log.warn("업주 서버 이벤트 전송 실패 eventId={} type={} orderId={} : {}", event.eventId(), event.eventType(), event.orderId(), e.getMessage());
        }
    }
}
