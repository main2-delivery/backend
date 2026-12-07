package com.main2.delivery.customer.dto.store;

import com.main2.delivery.core.entity.MenuEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PRIVATE)   // Redis 캐시에서 JSON → 객체로 되돌릴 때 Jackson이 사용
public class MenuResponse {

    private Long menuId;
    private String menuName;
    private String description;
    private Integer price;
    private String imageUrl;
    private boolean soldOut;
    private boolean representative;

    public MenuResponse(MenuEntity menu) {
        this.menuId = menu.getId();
        this.menuName = menu.getMenuName();
        this.description = menu.getDescription();
        this.price = menu.getPrice();
        this.imageUrl = menu.getImageUrl();
        this.soldOut = menu.isSoldOut();
        this.representative = menu.isRepresentative();
    }
}