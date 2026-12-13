package com.main2.delivery.store.dto.inbound;

import java.time.LocalDateTime;
import java.util.List;

import com.main2.delivery.store.repository.InboundItemRow;
import com.main2.delivery.store.repository.InboundRow;

// [목적] 입고 상세 = 송장 정보 + 품목들
public record InboundResponse(
    Long inboundId,
    Long supplierId,
    String supplierName,
    Long purchaseOrderId,
    long totalAmount,
    String memo,
    LocalDateTime receivedAt,
    LocalDateTime createdAt,
    List<InboundItemResponse> items
) {
    public static InboundResponse of(InboundRow row, List<InboundItemRow> items){
        return new InboundResponse(row.inboundId(), row.supplierId(), row.supplierName(), row.purchaseOrderId(), row.totalAmount(),
                row.memo(), row.receivedAt(), row.createdAt(),
                items.stream().map(InboundItemResponse::from).toList());
    }
}
