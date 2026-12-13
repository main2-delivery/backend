package com.main2.delivery.store.repository;

import java.time.LocalDateTime;

// [목적] 거래처 한 줄
public record SupplierRow(
    Long supplierId,
    String name,
    String phone,
    String managerName,
    String memo,
    LocalDateTime createdAt
) {
}
