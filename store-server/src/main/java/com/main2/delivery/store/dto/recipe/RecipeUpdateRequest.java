package com.main2.delivery.store.dto.recipe;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// [목적] 메뉴 레시피 통째로 저장. 빈 목록이면 레시피를 비움 (이 메뉴는 차감 안 함)
public record RecipeUpdateRequest(
    @NotNull(message = "재료 목록은 필수입니다.")
    @Size(max = 50, message = "재료는 50개 이하입니다.")
    List<@Valid @NotNull(message = "재료 줄이 비어 있습니다.") RecipeItemRequest> items
) {
}