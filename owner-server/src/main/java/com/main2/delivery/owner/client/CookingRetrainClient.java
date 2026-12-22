package com.main2.delivery.owner.client;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.internal.InternalApiKeyFilter;
import com.main2.delivery.owner.exception.OwnerErrorCode;

import lombok.extern.slf4j.Slf4j;

// 조리 모델 재학습 ml-python 호출 (DUDU-116, V30). POST /cooking/retrain
// 예측(CookingMlClient, 2초)과 달리 학습이라 오래 걸릴 수 있어 읽기 제한 60초. 실패는 503 예외 (주문 흐름과 무관)
@Slf4j
@Component
public class CookingRetrainClient {

    private final RestClient restClient;

    public CookingRetrainClient(RestClient.Builder builder,
            @Value("${internal.ml-base-url}") String mlBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(1));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.restClient = builder.clone()
                .baseUrl(mlBaseUrl)
                .defaultHeader(InternalApiKeyFilter.HEADER, apiKey)
                .requestFactory(factory)
                .build();
    }

    // source: "real" / "demo", train·gate: {features: 입력 13개, actual_minutes: 정답}
    public Result retrain(String source, List<Map<String, Object>> train, List<Map<String, Object>> gate) {
        try {
            Result result = restClient.post()
                    .uri("/cooking/retrain")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("source", source, "train", train, "gate", gate))
                    .retrieve()
                    .body(Result.class);
            if (result == null || result.version() == null || result.oldScores() == null || result.newScores() == null) {
                throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_FAILED);
            }
            return result;
        } catch (RestClientException e) {
            log.warn("조리 모델 재학습 호출 실패 source={} : {}", source, e.getMessage());
            throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_FAILED);
        }
    }

    public record Result(
            @JsonProperty("version") String version,
            @JsonProperty("base_version") String baseVersion,
            @JsonProperty("promoted") boolean promoted,
            @JsonProperty("old") Scores oldScores,
            @JsonProperty("new") Scores newScores,
            @JsonProperty("seconds") double seconds) {
    }

    public record Scores(double mae, double pinball, double coverage) {
    }
}
