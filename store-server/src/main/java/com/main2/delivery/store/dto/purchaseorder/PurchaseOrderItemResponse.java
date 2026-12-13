package com.main2.delivery.store.dto.purchaseorder;

import com.main2.delivery.store.repository.PurchaseOrderItemRow;

// [목적] 발주 품목. 남은 양 = 주문량 - 받은 양 (더 받았으면 0)
public record PurchaseOrderItemResponse(
    Long purchaseOrderItemId,
    Long ingredientId,
    String ingredientName,
    String unit,
    String packName,
    long packQty,
    long packPrice,
    long packCount,
    long lineAmount,
    long orderedQty,
    long receivedQty,
    long remainingQty
) {
    public static PurchaseOrderItemResponse from(PurchaseOrderItemRow row){
        return new PurchaseOrderItemResponse(
                row.purchaseOrderItemId(), row.ingredientId(), row.ingredientName(), row.unit(),
                row.packName(), row.packQty(), row.packPrice(), row.packCount(),
                row.packPrice() * row.packCount(),
                row.orderedQty(), row.receivedQty(),
                Math.max(0, row.orderedQty() - row.receivedQty()));
    }
}
