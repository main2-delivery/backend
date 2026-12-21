package com.main2.delivery.common.event;

import java.time.Instant;
import java.util.UUID;

// [목적] 업주 서버 → 매장 관리 서버: 메뉴의 "지금 상태 전체"
//  - 바뀐 칸만이 아니라 전체를 보냄 → 받는 쪽은 덮어쓰기만 (두 번 와도 결과 같음)
//  - occurredAt 으로 늦게 도착한 옛 이벤트를 무시
public record MenuEvent(
        String eventId,          // 이벤트 번호 (로그·추적용)
        MenuEventType eventType,
        Instant occurredAt,      // 서버끼리는 시간대 없는 Instant
        Long storeId,
        Long menuId,
        String name,
        Integer price,           // null = 가격 미표기
        boolean deleted
) {
    public static MenuEvent of(MenuEventType type, Long storeId, Long menuId,
                               String name, Integer price, boolean deleted) {
        return new MenuEvent(UUID.randomUUID().toString(), type, Instant.now(),
                storeId, menuId, name, price, deleted);
    }
}