package com.main2.delivery.customer.controller.webhook;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.customer.dto.payment.TossWebhookEvent;
import com.main2.delivery.customer.service.payment.TossWebhookService;
import com.main2.delivery.customer.service.payment.WebhookResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 토스 웹훅 수신 (토스 개발자센터에 등록하는 주소)
// /api 밖이라 로그인 없이 열려 있음 (공통 SecurityConfig: /api 밖은 permitAll) → 본문은 믿지 않고 토스에 다시 조회
// 10초 안에 200을 못 받으면 토스가 재전송: 처리했거나 무시할 건 200, 우리 쪽 오류는 500(재전송 받기)
@Slf4j 
@RestController 
@RequiredArgsConstructor 
public class TossWebhookController {
    private final TossWebhookService tossWebhookService;

    @PostMapping("/webhooks/toss")
    public ResponseEntity<Void> receive(@RequestBody TossWebhookEvent event){
        try{
            WebhookResult result = tossWebhookService.handle(event);
            log.info("토스 웹훅 처리 eventType={} orderId={} -> {}",
                event == null ? null : event.eventType(), event == null ? null : event.orderId(), result);
                return ResponseEntity.ok().build();
        }catch(RuntimeException e){
            log.error("토스 웹훅 처리 실패 -> 500 (토스가 재전송) orderId={}", event == null ? null : event.orderId(), e);
            return ResponseEntity.internalServerError().build();
        }
    }
}
