package com.main2.delivery.owner.client;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.main2.delivery.common.internal.InternalApiKeyFilter;

import lombok.extern.slf4j.Slf4j;

// 조리시간 예측 ml-python 호출 (DUDU-118). POST /cooking/predict
// 실패(꺼짐·시간 초과·503·잘못된 응답)는 예외 대신 빈 값 → 부르는 쪽이 가게 통계로 대신함. 주문 흐름은 절대 막지 않음
// 요청·응답 이름은 ml-python 계약 그대로 snake_case
@Slf4j
@Component
public class CookingMlClient {

    private final RestClient restClient;

    public CookingMlClient(RestClient.Builder builder,
            @Value("${internal.ml-base-url}") String mlBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(500));
        factory.setReadTimeout(Duration.ofSeconds(2));   // 첫 요청은 모델을 읽느라 1초 정도 걸릴 수 있음
        this.restClient = builder.clone()
                .baseUrl(mlBaseUrl)
                .defaultHeader(InternalApiKeyFilter.HEADER, apiKey)
                .requestFactory(factory)
                .build();
    }

    // mode: "normal" / "busy", source: "real"(배속 1) / "demo"(배속 > 1), features: 입력 13개
    public Optional<Prediction> predict(Long orderId, Long storeId, String mode, String source, Map<String, Object> features) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("order_id", orderId);
        body.put("store_id", storeId);
        body.put("mode", mode);
        body.put("source", source);
        body.put("features", features);
        try {
            Prediction result = restClient.post()
                    .uri("/cooking/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Prediction.class);
            if (result == null || result.decision() == null || result.displayMinutes() == null) {
                log.warn("조리 예측 응답이 비어 있음 orderId={}", orderId);
                return Optional.empty();
            }
            return Optional.of(result);
        } catch (RestClientException e) {
            log.warn("조리 예측 호출 실패 orderId={} : {}", orderId, e.getMessage());
            return Optional.empty();
        }
    }

    // ml-python 응답 (필요한 것만)
    public record Prediction(
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("adjusted_p50") Double p50,
            @JsonProperty("adjusted_p75") Double p75,
            @JsonProperty("display_minutes") Integer displayMinutes,
            @JsonProperty("decision") String decision) {
    }
}
