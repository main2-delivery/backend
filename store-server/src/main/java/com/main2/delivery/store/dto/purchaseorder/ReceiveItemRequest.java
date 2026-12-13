package com.main2.delivery.store.dto.purchaseorder;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

// [목적] 발주서 입고 한 줄: 어느 품목을, 실제로 기준 단위 얼마나, 얼마에 받았나
public record ReceiveItemRequest(
    @NotNull(message = "발주 품목은 필수입니다.")
    Long purchaseOrderItemId,

    @NotNull(message = "입고 수량은 필수입니다.")
    @Positive(message = "입고 수량은 1 이상입니다.")
    Long quantity,

    @NotNull(message = "금액은 필수입니다.")
    @PositiveOrZero(message = "금액은 0 이상입니다.")
    Long amount
) {
}
