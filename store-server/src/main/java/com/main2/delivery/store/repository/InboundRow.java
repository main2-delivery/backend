package com.main2.delivery.store.repository;

import java.time.LocalDateTime;

// [목적] 입고 1건 (송장). 거래처가 삭제됐어도 이름은 보여 줌, 거래처 없이 산 것이면 supplierId·supplierName 이 null
public record InboundRow(
    Long inboundId,
    Long supplierId,
    String supplierName,
    Long purchaseOrderId,       // 발주서로 받은 입고면 번호, 직접 입고는 null
    long totalAmount,
    int itemCount,
    String memo,
    LocalDateTime receivedAt,
    LocalDateTime createdAt
) {
}
