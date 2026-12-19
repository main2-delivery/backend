package com.main2.delivery.store.dto.recipe;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// [목적] 레시피 한 줄: 메뉴 1개에 이 재료를 기준 단위(g·ml·개)로 얼마나
public record RecipeItemRequest(
    @NotNull(message = "재료는 필수입니다.")
    Long ingredientId,

    @NotNull(message = "사용량은 필수입니다.")
    @Positive(message = "사용량은 1 이상입니다.")
    @Max(value = 1_000_000, message = "사용량은 1,000,000 이하입니다.")
    Long quantity
) {
}