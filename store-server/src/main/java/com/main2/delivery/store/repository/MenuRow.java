package com.main2.delivery.store.repository;

// recipeCount: 레시피에 넣은 재료 수 (0 이면 팔아도 재고가 안 빠짐)
public record MenuRow(Long menuId, String name, Integer price, int recipeCount) {
    
}
