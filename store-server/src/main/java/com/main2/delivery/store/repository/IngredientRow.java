package com.main2.delivery.store.repository;

import java.util.Map;

public record IngredientRow(Long ingredientId, String name, String unit, Long stock, Long safetyStock,
    // customValues: 항목 번호 → 값 (텍스트 String, 숫자 BigDecimal, 날짜 LocalDate, 비어 있으면 null)
    Map<Long, Object> customValues
) {
    
}
