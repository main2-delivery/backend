package com.main2.delivery.store.dto.supplier;

import java.time.LocalDateTime;

import com.main2.delivery.store.repository.SupplierRow;

public record SupplierResponse(
    Long supplierId,
    String name,
    String phone,
    String managerName,
    String memo,
    LocalDateTime createdAt
) {
    public static SupplierResponse from(SupplierRow row){
        return new SupplierResponse(row.supplierId(), row.name(), row.phone(), row.managerName(), row.memo(), row.createdAt());
    }
}
