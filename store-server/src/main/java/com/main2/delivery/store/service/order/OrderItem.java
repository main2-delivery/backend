package com.main2.delivery.store.service.order;

// [목적] 접수된 주문의 품목 한 줄: 메뉴 몇 개
public record OrderItem(Long menuId, long quantity) {
}
