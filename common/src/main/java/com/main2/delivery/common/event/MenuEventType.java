package com.main2.delivery.common.event;

// [목적] 메뉴 이벤트 종류. RabbitMQ 라우팅 키는 routingKey() → menu.created 등
public enum MenuEventType {
    MENU_CREATED,   // 등록·복사
    MENU_UPDATED,   // 이름·가격 등 수정
    MENU_DELETED;   // 삭제 표시

    // [목적] OrderEventType 과 같은 규칙: MENU_CREATED → menu.created
    public String routingKey() {
        return name().toLowerCase().replace('_', '.');
    }
}