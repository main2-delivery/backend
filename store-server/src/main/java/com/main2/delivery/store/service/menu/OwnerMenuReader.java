package com.main2.delivery.store.service.menu;

import java.util.List;

// [목적] 업주 서버에서 가게 메뉴 전체를 읽어 옴 (구현: client/OwnerServerMenuClient)
public interface OwnerMenuReader {

    record OwnerMenu(Long menuId, String name, Integer price) {
    }

    List<OwnerMenu> findMenus(Long storeId);
}