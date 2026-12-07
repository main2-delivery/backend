package com.main2.delivery.customer.service.payment;

// 웹훅 처리 결과 (로그-테스트용)
public enum WebhookResult {
    IGNORED,            // 관심 없는 이벤트, 우리에게 없는 결제, 위조(토스에 기록 없음)
    IN_PROGRESS,        // 승인 중·환불 진행 중 → 스케줄러가 처리
    MATCHED,            // 토스와 같음
    SYNCED,             // 토스에서 직접 취소된 걸 우리 DB에 반영
    MISMATCH_RECORDED   // 자동으로 못 고치는 불일치 → 대사 기록(TOSS_MISMATCH)
}
