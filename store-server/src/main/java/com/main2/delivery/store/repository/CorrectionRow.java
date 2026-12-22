package com.main2.delivery.store.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// [목적] 보정 계산 결과 한 줄 (재료·메뉴 이름 포함)
public record CorrectionRow(
    Long suggestionId,
    Long ingredientId,
    String ingredientName,
    String unit,
    Long menuId,
    String menuName,
    LocalDateTime computedAt,
    Integer intervalCount,
    Long recipeQty,
    BigDecimal k,
    BigDecimal sd,
    BigDecimal kCommon,
    BigDecimal wastePerDay,
    Long newQty,
    Boolean suggest,
    String status,
    LocalDateTime respondedAt
) {
}
