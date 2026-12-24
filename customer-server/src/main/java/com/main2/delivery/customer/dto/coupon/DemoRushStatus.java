package com.main2.delivery.customer.dto.coupon;

// 시연 러시 진행 상황 (전부 서버 실제 값)
public record DemoRushStatus(
        Long eventId,
        long total,        // 가상 사용자 수 (999)
        long arrived,      // 지금까지 도착한 요청
        long processed,    // Redis Lua 판정이 끝난 요청
        long issued,       // 가상 사용자 중 받은 수
        long soldOut,      // 가상 사용자 중 마감으로 못 받은 수
        Integer remaining, // 지금 남은 쿠폰 (Redis 재고)
        boolean done       // 999명 판정이 다 끝났는지
) {
}