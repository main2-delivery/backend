package com.main2.delivery.store.dto.purchaseorder;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.main2.delivery.store.repository.PurchaseOrderRow;

// [목적] 발주서 목록 한 줄
public record PurchaseOrderSummaryResponse(
    Long purchaseOrderId,
    Long supplierId,
    String supplierName,
    String status,
    String statusLabel,
    LocalDate expectedDate,
    long totalAmount,
    int itemCount,
    LocalDateTime createdAt,
    LocalDateTime confirmedAt
) {
    public static PurchaseOrderSummaryResponse from(PurchaseOrderRow row){
        return new PurchaseOrderSummaryResponse(row.purchaseOrderId(), row.supplierId(), row.supplierName(),
                row.status().name(), row.status().getLabel(), row.expectedDate(), row.totalAmount(), row.itemCount(),
                row.createdAt(), row.confirmedAt());
    }
}
