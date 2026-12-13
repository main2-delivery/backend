package com.main2.delivery.customer.repository.store;

// 검색용: 가게 ID + 메뉴 이름만 (엔티티 전체를 안 읽음)
public interface MenuNameRow {
    Long getStoreId();
    String getMenuName();
}