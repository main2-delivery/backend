package com.main2.delivery.store.dto.ingredient;

import java.util.Map;

import com.main2.delivery.store.repository.IngredientRow;

public record IngredientResponse (Long ingredientId, String name, String unit, Long stock, Long safetyStock,
    // customValues 키는 항목 번호. JSON 에서는 "1" 같은 문자열 키로 나감
    Map<Long, Object> customValues
){

    public static IngredientResponse from(IngredientRow row){
        return new IngredientResponse(row.ingredientId(), row.name(), row.unit(), row.stock(), row.safetyStock(), row.customValues());
    }
}


