package com.main2.delivery.store.dto.ingredient;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record IngredientUpdateRequest(
    @NotBlank(message = "재료 이름은 필수입니다.")
    @Size(max = 50, message = "재료 이름은 50자 이하입니다.")
    String name,

    @NotNull(message = "안전 재고는 필수입니다")
    @PositiveOrZero(message = "안전 재고는 0 이상입니다.")
    Long safetyStock,

    Map<Long, Object> customValues
) {
    
}
