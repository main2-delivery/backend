package com.main2.delivery.customer.service.payment;

import java.util.List;
import java.util.Set;

import com.main2.delivery.customer.dto.payment.ReconciliationItem;

// 토스 대사 결과: 불일치 / 확인한 건수 / 토스 장애로 확인 못 한 결제
public record TossCheckResult(List<ReconciliationItem> items, int checkedCount, Set<Long> uncheckedPaymentIds){
}