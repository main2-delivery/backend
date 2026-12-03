package com.main2.delivery.customer.service.payment;

// 환불 준비가 끝난 값 (트랜잭션 밖에서 토스 호출에 씀). 재시도 때도 같은 사유를 보내려고 reason 포함
public record RefundTarget(Long cancelId, Long paymentId, String paymentKey, int amount, String idempotencyKey, String reason){
}
