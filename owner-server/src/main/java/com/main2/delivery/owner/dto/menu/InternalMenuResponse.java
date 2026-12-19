package com.main2.delivery.owner.dto.menu;

import com.main2.delivery.core.entity.MenuEntity;

// [목적] 매장 관리 서버가 가입할 때 받아가는 메뉴 한 줄 (복사에 필요한 것만)
public record InternalMenuResponse(
    Long menuId, String name, Integer price
) {
    public InternalMenuResponse(MenuEntity menu){
        this(menu.getId(), menu.getMenuName(), menu.getPrice());
    }
}
