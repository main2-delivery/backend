package com.main2.delivery.store.repository;

import com.main2.delivery.store.service.purchaseorder.PurchaseOrderStatus;

// [목적] 발주서 목록 조건. null 인 칸은 조건에서 뺌
public record PurchaseOrderSearch(
    PurchaseOrderStatus status,
    Long supplierId,
    Long before,
    int limit
) {
}
