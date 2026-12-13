package com.main2.delivery.store.dto.purchaseorder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.main2.delivery.store.dto.inbound.InboundSummaryResponse;
import com.main2.delivery.store.repository.PurchaseOrderRow;

// [목적] 발주서 상세 = 발주서 정보 + 품목(주문·받은·남은 양) + 이 발주서로 받은 입고들
public record PurchaseOrderResponse(
    Long purchaseOrderId,
    Long supplierId,
    String supplierName,
    String status,
    String statusLabel,
    LocalDate expectedDate,
    String memo,
    long totalAmount,
    LocalDateTime createdAt,
    LocalDateTime confirmedAt,
    LocalDateTime cancelledAt,
    List<PurchaseOrderItemResponse> items,
    List<InboundSummaryResponse> inbounds
) {
    public static PurchaseOrderResponse of(PurchaseOrderRow row, List<PurchaseOrderItemResponse> items,
                                           List<InboundSummaryResponse> inbounds){
        return new PurchaseOrderResponse(row.purchaseOrderId(), row.supplierId(), row.supplierName(),
                row.status().name(), row.status().getLabel(), row.expectedDate(), row.memo(), row.totalAmount(),
                row.createdAt(), row.confirmedAt(), row.cancelledAt(), items, inbounds);
    }
}
