package com.main2.delivery.store.dto.inbound;

import java.time.LocalDateTime;

import com.main2.delivery.store.repository.InboundRow;

// [목적] 입고 목록 한 줄 (품목은 상세에서)
public record InboundSummaryResponse(
    Long inboundId,
    Long supplierId,
    String supplierName,
    Long purchaseOrderId,
    long totalAmount,
    int itemCount,
    String memo,
    LocalDateTime receivedAt,
    LocalDateTime createdAt
) {
    public static InboundSummaryResponse from(InboundRow row){
        return new InboundSummaryResponse(row.inboundId(), row.supplierId(), row.supplierName(), row.purchaseOrderId(), row.totalAmount(),
                row.itemCount(), row.memo(), row.receivedAt(), row.createdAt());
    }
}
