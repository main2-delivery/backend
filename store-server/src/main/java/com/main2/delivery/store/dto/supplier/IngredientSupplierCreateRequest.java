package com.main2.delivery.store.dto.supplier;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// [목적] 재료에 거래처 연결 추가: 어느 거래처에서, 어떤 포장으로, 얼마에
public record IngredientSupplierCreateRequest(
    @NotNull(message = "거래처는 필수입니다.")
    Long supplierId,

    @NotBlank(message = "포장 이름은 필수입니다.")
    @Size(max = 10, message = "포장 이름은 10자 이하입니다.")
    String packName,

    @NotNull(message = "포장 수량은 필수입니다.")
    @Positive(message = "포장 수량은 1 이상입니다.")
    Long packQty,

    @NotNull(message = "포장 가격은 필수입니다.")
    @PositiveOrZero(message = "포장 가격은 0 이상입니다.")
    Long packPrice
) {
}
