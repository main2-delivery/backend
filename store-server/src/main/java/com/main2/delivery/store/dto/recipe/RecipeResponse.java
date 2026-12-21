package com.main2.delivery.store.dto.recipe;

import java.util.List;

// [목적] 메뉴 하나의 레시피. items 가 비어 있으면 아직 레시피 없음
public record RecipeResponse(Long menuId, String menuName, List<RecipeItemResponse> items) {
}