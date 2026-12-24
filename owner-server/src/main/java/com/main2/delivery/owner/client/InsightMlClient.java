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

// 운영 인사이트 ml-python 호출 (DUDU-131). POST /insight/daily
// ml-python 이 LLM(Gemini) 시간 초과(20초)면 규칙 문구로 바꿔서라도 200 을 주므로 읽기 제한은 그보다 넉넉히 30초
@Slf4j
@Component
public class InsightMlClient {

    private final RestClient restClient;

    public InsightMlClient(RestClient.Builder builder,
            @Value("${internal.ml-base-url}") String mlBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(1));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = builder.clone()
                .baseUrl(mlBaseUrl)
                .defaultHeader(InternalApiKeyFilter.HEADER, apiKey)
                .requestFactory(factory)
                .build();
    }

    // metrics: {key, label, value, unit, previous, higher_is_better} / notes: 짧은 참고 문장
    public Result daily(String period, List<Map<String, Object>> metrics, List<String> notes) {
        try {
            Result result = restClient.post()
                    .uri("/insight/daily")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("period", period, "metrics", metrics, "notes", notes))
                    .retrieve()
                    .body(Result.class);
            if (result == null || result.actions() == null || result.actions().isEmpty()) {
                throw new BusinessException(OwnerErrorCode.INSIGHT_FAILED);
            }
            return result;
        } catch (RestClientException e) {
            log.warn("운영 인사이트 호출 실패 : {}", e.getMessage());
            throw new BusinessException(OwnerErrorCode.INSIGHT_FAILED);
        }
    }

    public record Result(
            @JsonProperty("actions") List<Action> actions,
            @JsonProperty("source") String source,
            @JsonProperty("model") String model,
            @JsonProperty("fallback_reason") String fallbackReason) {
    }

    public record Action(
            @JsonProperty("title") String title,
            @JsonProperty("evidence") String evidence,
            @JsonProperty("action") String action) {
    }
}
