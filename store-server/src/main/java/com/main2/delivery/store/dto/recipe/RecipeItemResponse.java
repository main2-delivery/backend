package com.main2.delivery.store.dto.recipe;

import com.main2.delivery.store.repository.RecipeItemRow;

// [목적] 레시피 한 줄 (재료 이름·단위 포함)
public record RecipeItemResponse(Long ingredientId, String ingredientName, String unit, Long quantity) {
    public RecipeItemResponse(RecipeItemRow row){
        this(row.ingredientId(), row.ingredientName(), row.unit(), row.quantity());
    }
}