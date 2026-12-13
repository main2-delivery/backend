package com.main2.delivery.store.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.main2.delivery.store.service.purchaseorder.PurchaseOrderStatus;

// [목적] 발주서 1장 + 거래처 이름 (거래처가 삭제됐어도 이름은 보여 줌) + 품목 수
public record PurchaseOrderRow(
    Long purchaseOrderId,
    Long supplierId,
    String supplierName,
    PurchaseOrderStatus status,
    LocalDate expectedDate,
    String memo,
    long totalAmount,
    int itemCount,
    LocalDateTime createdAt,
    LocalDateTime confirmedAt,
    LocalDateTime cancelledAt
) {
}
