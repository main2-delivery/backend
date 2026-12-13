package com.main2.delivery.store.repository;

// [목적] 재료-거래처 연결 한 줄 + 화면에 보여 줄 재료·거래처 이름
public record IngredientSupplierRow(
    Long ingredientSupplierId,
    Long ingredientId,
    String ingredientName,
    String unit,
    Long supplierId,
    String supplierName,
    String packName,
    long packQty,
    long packPrice,
    boolean isDefault
) {
}
