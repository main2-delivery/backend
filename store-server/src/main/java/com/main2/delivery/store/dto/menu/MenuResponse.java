package com.main2.delivery.store.dto.menu;

import com.main2.delivery.store.repository.MenuRow;

// [목적] 레시피 화면의 메뉴 한 줄
public record MenuResponse(Long menuId, String name, Integer price, int recipeCount) {
    public MenuResponse(MenuRow row){
        this(row.menuId(), row.name(), row.price(), row.recipeCount());
    }
}