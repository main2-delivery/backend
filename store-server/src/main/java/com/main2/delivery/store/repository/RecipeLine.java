package com.main2.delivery.store.repository;

// [목적] 차감 계산용 레시피 한 줄: 메뉴 1개에 이 재료 몇
public record RecipeLine(Long menuId, Long ingredientId, Long quantity) {
}
