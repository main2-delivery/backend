package com.main2.delivery.customer.client.chat;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.customer.dto.chat.ChatAgentRequest;
import com.main2.delivery.customer.dto.chat.ChatResponse;
import com.main2.delivery.customer.dto.chat.FaqItem;

import lombok.extern.slf4j.Slf4j;

// 고객 서버 → ml-python AI 상담 챗봇 (내부 키). 음성 주문 VoiceAgentClient 와 같은 방식
@Slf4j
@Component
public class ChatAgentClient {

    private final RestClient restClient;

    public ChatAgentClient(
            RestClient.Builder builder,
            @Value("${internal.ml-base-url}") String mlBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(20));   // 임베딩 + LLM 최대 10초 + 여유
        this.restClient = builder
                .baseUrl(mlBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    // 실패해도 예외 대신 안내 문구를 돌려줌 (상담이 안 된다고 앱 전체가 에러가 나면 안 되니까)
    public ChatResponse ask(ChatAgentRequest request) {
        try {
            ChatResponse response = restClient.post()
                    .uri("/chat")
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
            return response != null ? response : ChatResponse.unavailable();
        } catch (RestClientException e) {
            log.warn("AI 상담 챗봇 호출 실패 userId={} : {}", request.userId(), e.getMessage());
            return ChatResponse.unavailable();
        }
    }

    // 자주 묻는 질문 목록. 실패하면 빈 목록 (앱은 "불러오지 못했어요" 표시)
    public List<FaqItem> faq() {
        try {
            List<FaqItem> items = restClient.get()
                    .uri("/chat/faq")
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<FaqItem>>() {});
            return items != null ? items : List.of();
        } catch (RestClientException e) {
            log.warn("FAQ 조회 실패 : {}", e.getMessage());
            return List.of();
        }
    }
}
