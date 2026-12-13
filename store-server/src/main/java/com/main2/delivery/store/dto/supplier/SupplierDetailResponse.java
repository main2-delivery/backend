package com.main2.delivery.store.dto.supplier;

import java.util.List;

// [목적] 거래처 상세 = 거래처 정보 + 이 거래처에서 사는 재료들
public record SupplierDetailResponse(
    SupplierResponse supplier,
    List<IngredientSupplierResponse> items
) {
}
