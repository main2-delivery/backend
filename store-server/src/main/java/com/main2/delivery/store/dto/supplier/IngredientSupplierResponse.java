package com.main2.delivery.store.dto.supplier;

import com.main2.delivery.store.repository.IngredientSupplierRow;

// [목적] 재료-거래처 연결. 재료 화면(거래처 목록)과 거래처 화면(재료 목록) 둘 다 이 모양
public record IngredientSupplierResponse(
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
    public static IngredientSupplierResponse from(IngredientSupplierRow row){
        return new IngredientSupplierResponse(
                row.ingredientSupplierId(), row.ingredientId(), row.ingredientName(), row.unit(),
                row.supplierId(), row.supplierName(), row.packName(), row.packQty(), row.packPrice(), row.isDefault());
    }
}
