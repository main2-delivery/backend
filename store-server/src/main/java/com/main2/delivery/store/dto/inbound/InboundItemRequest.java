package com.main2.delivery.store.dto.inbound;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

// [목적] 입고 품목 한 줄: 어떤 재료를, 기준 단위로 얼마나, 얼마에
public record InboundItemRequest(
    @NotNull(message = "재료는 필수입니다.")
    Long ingredientId,

    @NotNull(message = "입고 수량은 필수입니다.")
    @Positive(message = "입고 수량은 1 이상입니다.")
    Long quantity,

    @NotNull(message = "금액은 필수입니다.")
    @PositiveOrZero(message = "금액은 0 이상입니다.")
    Long amount
) {
}
