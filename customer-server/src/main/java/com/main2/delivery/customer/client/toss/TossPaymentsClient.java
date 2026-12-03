package com.main2.delivery.customer.client.toss;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// 토스페이먼츠 코어 API 호출 (DUDU-71)
// - 타임아웃·연결 실패는 ResourceAccessException 그대로 던짐 → 결과를 모르는 경우라 부르는 쪽이 처리
// - 4xx·5xx는 TossPaymentException으로 바꿔 던짐
@Slf4j
@Component
public class TossPaymentsClient {
    private final RestClient restClient;
    private final JsonMapper jsonMapper;

    public TossPaymentsClient(
            RestClient.Builder builder,
            JsonMapper jsonMapper,
            @Value("${toss.base-url}") String baseUrl,
            @Value("${toss.secret-key}") String secretKey) {
        if (secretKey.isBlank()) {
            log.warn("TOSS_SECRET_KEY가 비어 있어요. .env에 토스 테스트 시크릿 키를 넣어야 결제 승인이 됩니다.");
        }
        // [1] 인증: 시크릿 키 뒤에 ':'를 붙여 Base64 (비밀번호 없는 Basic 인증)
        String basic = Base64.getEncoder().encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(30));   // 카드사 응답이 느릴 수 있어서 넉넉히

        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                .requestFactory(factory)
                .build();
        this.jsonMapper = jsonMapper;
    }

    // [2] 결제 승인. 같은 멱등키로 다시 보내면 토스가 처음 결과를 그대로 돌려줌 (이중 결제 방지)
    public TossConfirmResult confirm(String paymentKey, String orderId, int amount, String idempotencyKey) {
        String raw;
        try {
            raw = restClient.post()
                    .uri("/v1/payments/confirm")
                    .header("Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("paymentKey", paymentKey, "orderId", orderId, "amount", amount))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw toTossException(e);
        }
        TossPaymentResponse payment = jsonMapper.readValue(raw, TossPaymentResponse.class);
        return new TossConfirmResult(payment, raw);
    }

    // [4] 결제 취소(환불). cancelAmount만큼 환불(전액이면 남은 금액 전부). 멱등키로 두 번 환불 방지
    public TossConfirmResult cancel(String paymentKey, String cancelReason, int cancelAmount, String idempotencyKey){
        String raw;
        try{
            raw = restClient.post()
                        .uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("cancelReason", cancelReason, "cancelAmount", cancelAmount))
                        .retrieve()
                        .body(String.class);
        }catch(RestClientResponseException e){
            throw toTossException(e);
        }
        TossPaymentResponse payment = jsonMapper.readValue(raw, TossPaymentResponse.class);
        return new TossConfirmResult(payment, raw);
    }
    
    // [5] 주문번호로 결제 조회(결과를 모를때 복구할때 토스 기록 확인). 결제 기록이 없으면 404
    public TossConfirmResult getByOrderId(String orderId){
        String raw;
        try{
            raw = restClient.get()
                        .uri("/v1/payments/orders/{orderId}", orderId)
                        .retrieve()
                        .body(String.class);
        }catch(RestClientResponseException e){
            throw toTossException(e);
        }
        TossPaymentResponse payment = jsonMapper.readValue(raw, TossPaymentResponse.class);
        return new TossConfirmResult(payment, raw);
    }
 
    // [3] 토스 에러 본문 {code, message}를 꺼내서 예외로
    private TossPaymentException toTossException(RestClientResponseException e) {
        String raw = e.getResponseBodyAsString();
        String code = "UNKNOWN";
        String message = "결제 승인에 실패했어요.";
        try {
            TossError error = jsonMapper.readValue(raw, TossError.class);
            if (error.code() != null) {
                code = error.code();
            }
            if (error.message() != null) {
                message = error.message();
            }
        } catch (Exception ignore) {
            // 본문이 JSON이 아니면 기본값 사용
        }
        log.warn("토스 승인 거절 status={} code={} message={}", e.getStatusCode().value(), code, message);
        return new TossPaymentException(e.getStatusCode().value(), code, message, raw);
    }

    record TossError(String code, String message) {
    }
}