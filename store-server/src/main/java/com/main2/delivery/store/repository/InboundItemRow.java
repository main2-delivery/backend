package com.main2.delivery.store.repository;

// [목적] 입고 품목 한 줄 + 재료 이름·단위
public record InboundItemRow(
    Long inboundItemId,
    Long ingredientId,
    String ingredientName,
    String unit,
    long quantity,
    long amount,
    Long purchaseOrderItemId
) {
}
