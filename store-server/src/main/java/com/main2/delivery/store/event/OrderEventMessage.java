package com.main2.delivery.store.event;

import java.time.Instant;
import java.util.Map;

// [목적] 주문 이벤트(core-domain OrderEvent)를 store-server 에서 받는 모양
//  store-server 는 core-domain 을 쓰지 않으므로 필요한 칸만 같은 이름으로 받음 (나머지 칸은 무시됨)
//  eventType 예: ORDER_ACCEPTED, ORDER_CANCELED
//  payload.items (ORDER_ACCEPTED): [{menuId, quantity}, ...]
public record OrderEventMessage(
        String eventId,
        String eventType,
        Instant occurredAt,
        Long orderId,
        Long storeId,
        Map<String, Object> payload
) {
}
