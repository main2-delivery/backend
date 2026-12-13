package com.main2.delivery.customer.service.payment;

// 대사 결과를 저장한 뒤 숫자: 새로 발견 / 계속 남아 있음 / 이번에 해결됨
public record RecordResult(int newCount, int ongoingCount, int resolvedCount){
}