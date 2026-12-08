package com.main2.delivery.store.dto.ingredient;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record IngredientCreateRequest(
    @NotBlank(message = "재료 이름은 필수입니다.")
    @Size(max = 50, message = "재료이름은 50자 이하입니다.")
    String name,

    @NotBlank(message = "단위는 필수입니다.")
    @Pattern(regexp = "g|ml|개", message = "단위는 g, ml, 개 중 하나입니다.")
    String unit,

    @NotNull(message = "처음 수량은 필수입니다.")
    @PositiveOrZero(message = "수량은 0이상입니다")
    Long stock,

    @NotNull(message = "안전 재고는 필수입니다")
    @PositiveOrZero(message = "안전 재고는 0이상입니다")
    Long safetyStock,

    Map<Long, Object> customValues
) {
    
}
