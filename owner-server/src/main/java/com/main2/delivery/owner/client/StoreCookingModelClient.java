package com.main2.delivery.owner.client;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.internal.InternalApiKeyFilter;
import com.main2.delivery.owner.exception.OwnerErrorCode;

import lombok.extern.slf4j.Slf4j;

// 매장 전용 조리 모델 ml-python 호출 (DUDU-116 매장별 학습)
//   학습 POST /cooking/store-model/train (읽기 제한 60초, 실패는 503 예외 → 주문 흐름과 무관)
//   예측 POST /cooking/store-model/predict (읽기 제한 2초, 실패·모델 없음(404) → 빈 값 → 공통 모델로 예측)
@Slf4j
@Component
public class StoreCookingModelClient {

    private final RestClient trainClient;
    private final RestClient predictClient;

    public StoreCookingModelClient(RestClient.Builder builder,
            @Value("${internal.ml-base-url}") String mlBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        this.trainClient = build(builder, mlBaseUrl, apiKey, Duration.ofSeconds(1), Duration.ofSeconds(60));
        this.predictClient = build(builder, mlBaseUrl, apiKey, Duration.ofMillis(500), Duration.ofSeconds(2));
    }

    private static RestClient build(RestClient.Builder builder, String url, String key, Duration connect, Duration read) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connect);
        factory.setReadTimeout(read);
        return builder.clone().baseUrl(url).defaultHeader(InternalApiKeyFilter.HEADER, key).requestFactory(factory).build();
    }

    // train·gate: {features: 입력 13개, actual_minutes: 정답}, 시간순
    public TrainResult train(Long storeId, String source, List<Map<String, Object>> train, List<Map<String, Object>> gate) {
        try {
            TrainResult result = trainClient.post()
                    .uri("/cooking/store-model/train")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("store_id", storeId, "source", source, "train", train, "gate", gate))
                    .retrieve()
                    .body(TrainResult.class);
            if (result == null || result.version() == null || result.oldScores() == null || result.newScores() == null) {
                throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_FAILED);
            }
            return result;
        } catch (RestClientException e) {
            log.warn("매장 조리 모델 학습 호출 실패 store={} source={} : {}", storeId, source, e.getMessage());
            throw new BusinessException(OwnerErrorCode.COOKING_RETRAIN_FAILED);
        }
    }

    public Optional<Prediction> predict(Long storeId, String source, Map<String, Object> features) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("store_id", storeId);
        body.put("source", source);
        body.put("features", features);
        try {
            Prediction result = predictClient.post()
                    .uri("/cooking/store-model/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Prediction.class);
            if (result == null || result.modelVersion() == null || result.p50() == null || result.p75() == null
                    || !Double.isFinite(result.p50()) || !Double.isFinite(result.p75()) || result.p50() < 0) {
                return Optional.empty();
            }
            return Optional.of(result);
        } catch (HttpClientErrorException.NotFound e) {
            log.warn("매장 조리 모델 파일 없음 store={} source={} → 공통 모델로 예측", storeId, source);
            return Optional.empty();
        } catch (RestClientException e) {
            log.warn("매장 조리 예측 호출 실패 store={} source={} : {}", storeId, source, e.getMessage());
            return Optional.empty();
        }
    }

    public record TrainResult(
            @JsonProperty("version") String version,
            @JsonProperty("base_version") String baseVersion,
            @JsonProperty("promoted") boolean promoted,
            @JsonProperty("old") Scores oldScores,
            @JsonProperty("new") Scores newScores,
            @JsonProperty("seconds") double seconds) {
    }

    public record Scores(double mae, double pinball, double coverage) {
    }

    public record Prediction(
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("p50") Double p50,
            @JsonProperty("p75") Double p75) {
    }
}
