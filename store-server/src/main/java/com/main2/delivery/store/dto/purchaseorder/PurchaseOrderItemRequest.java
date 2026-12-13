package com.main2.delivery.store.dto.purchaseorder;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// [목적] 발주 품목: 어떤 재료를 포장 몇 개. 포장·가격은 서버가 거래처 연결에서 가져옴
public record PurchaseOrderItemRequest(
    @NotNull(message = "재료는 필수입니다.")
    Long ingredientId,

    @NotNull(message = "포장 개수는 필수입니다.")
    @Positive(message = "포장 개수는 1 이상입니다.")
    Long packCount
) {
}
