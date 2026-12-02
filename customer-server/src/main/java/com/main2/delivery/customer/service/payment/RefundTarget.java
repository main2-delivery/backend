package com.main2.delivery.customer.service.payment;

// 환불 준비가 끝난 값 (트랜잭션 밖에서 토스 호출에 씀)
public record RefundTarget(Long cancelId, Long paymentId, String paymentKey, int amount, String idempotencyKey){
}
