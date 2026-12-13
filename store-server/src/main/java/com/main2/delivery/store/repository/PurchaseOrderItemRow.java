package com.main2.delivery.store.repository;

// [목적] 발주 품목 한 줄 + 재료 이름·단위. 포장·가격은 발주 당시 값
public record PurchaseOrderItemRow(
    Long purchaseOrderItemId,
    Long ingredientId,
    String ingredientName,
    String unit,
    String packName,
    long packQty,
    long packPrice,
    long packCount,
    long orderedQty,
    long receivedQty
) {
}
