package com.main2.delivery.store.dto.ingredient;

import com.main2.delivery.store.repository.IngredientRow;

public record IngredientResponse (Long ingredientId, String name, String unit, Long stock, Long safetyStock){

    public static IngredientResponse from(IngredientRow row){
        return new IngredientResponse(row.ingredientId(), row.name(), row.unit(), row.stock(), row.safetyStock());
    }
}


