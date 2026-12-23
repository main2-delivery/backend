package com.main2.delivery.owner.client;

import java.time.Duration;
import java.util.List;
import java.util.Map;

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

// 고객 이탈 예측 ml-python 호출 (DUDU-130). POST /churn/run {run_key}
// 데이터는 요청에 안 담음: 먼저 저장소(S3 / 개발 폴더)에 churn/<run_key>/train.csv·predict.csv 를 올리고 폴더 이름만 보냄
// ml-python 이 CSV 를 읽어 모델 3개(로지스틱·랜덤포레스트·LightGBM) 비교 → 테스트 AUC 1등으로 예측
// → predictions.csv·model.pkl·metrics.json 을 올리고 비교표·결과 위치를 응답
// 학습까지 해서 오래 걸릴 수 있어 읽기 제한 60초 (3천 명 기준 1~2초)
@Slf4j
@Component
public class ChurnMlClient {

    private final RestClient restClient;

    public ChurnMlClient(RestClient.Builder builder,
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

    public Result run(String runKey) {
        try {
            Result result = restClient.post()
                    .uri("/churn/run")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("run_key", runKey))
                    .retrieve()
                    .body(Result.class);
            if (result == null || result.modelVersion() == null || result.bestModel() == null || result.metrics() == null
                    || result.predictionsKey() == null) {
                throw new BusinessException(OwnerErrorCode.CHURN_RUN_FAILED);
            }
            return result;
        } catch (HttpClientErrorException.NotFound e) {   // 404: ml-python 이 CSV 를 못 찾음 (저장소·폴더 설정이 서로 다름)
            log.warn("이탈 예측 CSV 를 ml-python 이 못 찾음 (ML_DATA_STORE·ML_DATA_DIR·버킷 확인) : {}", e.getResponseBodyAsString());
            throw new BusinessException(OwnerErrorCode.CHURN_RUN_FAILED);
        } catch (HttpClientErrorException e) {   // 422: 데이터가 한쪽(전부 이탈/전부 유지)뿐이거나 너무 적음, CSV 칸이 다름
            log.warn("이탈 예측 입력 거절 : {}", e.getResponseBodyAsString());
            throw new BusinessException(OwnerErrorCode.CHURN_NOT_ENOUGH_DATA);
        } catch (RestClientException e) {
            log.warn("이탈 예측 호출 실패 : {}", e.getMessage());
            throw new BusinessException(OwnerErrorCode.CHURN_RUN_FAILED);
        }
    }

    public record Result(
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("best_model") String bestModel,                 // logistic / random_forest / lightgbm
            @JsonProperty("models") List<ModelScore> models,              // 3개 비교표
            @JsonProperty("metrics") Metrics metrics,
            @JsonProperty("importance") Map<String, Double> importance,
            @JsonProperty("predictions_key") String predictionsKey,       // churn/<run_key>/predictions.csv
            @JsonProperty("model_key") String modelKey,                   // churn/<run_key>/model.pkl
            @JsonProperty("prediction_count") int predictionCount) {
    }

    // 모델 하나의 테스트 성능 (화면 비교표·DB JSON 에 그대로 씀 → 저장할 때도 이 이름 그대로)
    public record ModelScore(
            @JsonProperty("name") String name,
            @JsonProperty("train_acc") double trainAcc,
            @JsonProperty("test_acc") double testAcc,
            @JsonProperty("f1") double f1,
            @JsonProperty("auc") double auc,
            @JsonProperty("top10_precision") double top10Precision,
            @JsonProperty("seconds") double seconds) {
    }

    public record Metrics(
            @JsonProperty("auc") double auc,
            @JsonProperty("top10_precision") double top10Precision,
            @JsonProperty("base_rate") double baseRate,
            @JsonProperty("train_rows") int trainRows,
            @JsonProperty("test_rows") int testRows) {
    }
}
