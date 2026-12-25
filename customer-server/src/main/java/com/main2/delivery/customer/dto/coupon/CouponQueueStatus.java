package com.main2.delivery.customer.dto.coupon;

// 대기열에서 내 상태 (전부 서버 Redis 기준 실제 값)
public record CouponQueueStatus(
        Long eventId,
        String status,     // WAITING: 줄 서는 중 / DONE: 처리 끝
        long position,     // 나의 대기 순서 (1부터). 꺼내져서 처리 중이면 0
        long waiting,      // 지금 줄에 서 있는 전체 인원
        String result,     // DONE: ISSUED 또는 실패 코드 (COUPON_SOLD_OUT, COUPON_ALREADY_ISSUED …)
        String message     // DONE: 안내 문구
) {
    public static CouponQueueStatus waiting(Long eventId, long position, long waiting) {
        return new CouponQueueStatus(eventId, "WAITING", position, waiting, null, null);
    }

    public static CouponQueueStatus done(Long eventId, long waiting, String result, String message) {
        return new CouponQueueStatus(eventId, "DONE", 0, waiting, result, message);
    }
}