package com.main2.delivery.customer.service.payment;

// 트랜잭션 ①이 검증을 마치고 토스 호출에 넘기는 값 (엔티티 대신 값만: 트랜잭션 밖에서 LAZY 안 건드리게)
// DUDU-113 타임딜: orderId, timeDealId 추가 → 토스 승인 직전 타임딜 차감과 실패 시 되돌림에 씀
public record PaymentConfirmTarget(Long paymentId, String pgOrderId, int amount, String idempotencyKey,
                                   Long orderId, Long timeDealId) {
}