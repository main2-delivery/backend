package com.main2.delivery.store.repository;

// [목적] 자동 발주 계산 때 재료 하나의 예측과 발주량 (DUDU-42). name·unit 은 읽을 때만 채움
public record AutoOrderPlanItemRow(
    Long ingredientId,
    String name,
    String unit,
    String method,
    int historyDays,
    int horizonDays,
    long forecastTotal,
    String daily,
    long stock,
    long incoming,
    long safetyStock,
    long orderQty,
    long packCount
) {
}
