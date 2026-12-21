package com.main2.delivery.customer.client.voice;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.customer.dto.voice.VoiceAgentRequest;
import com.main2.delivery.customer.dto.voice.VoiceAgentResult;
import com.main2.delivery.customer.exception.VoiceErrorCode;

import lombok.extern.slf4j.Slf4j;

// 고객 서버 → ml-python 음성 주문 해석 (내부 키)
@Slf4j
@Component
public class VoiceAgentClient {

    private final RestClient restClient;

    public VoiceAgentClient(
            RestClient.Builder builder,
            @Value("${internal.ml-base-url}") String mlBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(20));   // LLM 최대 15초 + 규칙 대체 여유
        this.restClient = builder
                .baseUrl(mlBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    public VoiceAgentResult parse(VoiceAgentRequest request) {
        try {
            return restClient.post()
                    .uri("/voice/parse")
                    .body(request)
                    .retrieve()
                    .body(VoiceAgentResult.class);
        } catch (RestClientException e) {
            log.warn("음성 주문 에이전트 호출 실패 userId={} : {}", request.userId(), e.getMessage());
            throw new BusinessException(VoiceErrorCode.VOICE_AGENT_UNAVAILABLE);
        }
    }
}