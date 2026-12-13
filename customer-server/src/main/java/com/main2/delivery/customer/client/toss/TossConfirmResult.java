package com.main2.delivery.customer.client.toss;

// 승인 결과: 검증에 쓸 필드 + 저장할 원문(JSON 문자열)
public record TossConfirmResult(TossPaymentResponse payment, String raw) {
}