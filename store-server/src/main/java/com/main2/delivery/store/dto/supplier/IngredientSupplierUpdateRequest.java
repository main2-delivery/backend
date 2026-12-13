package com.main2.delivery.store.dto.supplier;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// [목적] 포장·가격 수정 (거래처를 바꾸려면 연결을 지우고 새로 추가)
public record IngredientSupplierUpdateRequest(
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
