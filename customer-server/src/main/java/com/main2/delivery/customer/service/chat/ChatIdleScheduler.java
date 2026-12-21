package com.main2.delivery.customer.service.chat;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

// 채팅 상담 무응답 확인 (10초마다). 8분이면 종료 예고 푸시, 10분이면 종료
@Component
@RequiredArgsConstructor
public class ChatIdleScheduler {

    private final ChatSessionService chatSessionService;

    @Scheduled(fixedDelay = 10_000, initialDelay = 20_000)
    public void run() {
        chatSessionService.checkIdleSessions();
    }
}
