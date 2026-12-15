package com.main2.delivery.core.event;

// 주문 이벤트 종류. RabbitMQ 라우팅 키는 routingKey() (#57)
public enum OrderEventType {
    ORDER_CREATED,    // 고객 → 업주: 새 주문
    ORDER_CANCELED,   // 고객 → 업주: 접수 전 취소
    ORDER_ACCEPTED,   // 업주 → 고객: 접수
    ORDER_REJECTED,   // 업주 → 고객: 거절
    ORDER_COOKED,      // 업주 → 배달: 조리 완료 (배차 시작)
    DELIVERY_ASSIGNED, // 배달 → 고객·업주: 로봇 배정 (주문 상태는 COOKED 그대로, payload robotId·robotName)
    DELIVERY_STARTED,  // 배달 → 고객·업주: 가게에서 출발 (주문 상태 DELIVERING)
    DELIVERY_COMPLETED; // 배달 → 고객·업주: 배달 완료 (주문 상태 DELIVERED)

    // RabbitMQ 라우팅 키. ORDER_CREATED → order.created, DELIVERY_ASSIGNED → delivery.assigned
    // topic 교환기는 점(.)으로 단어를 나눠서, 받는 쪽이 delivery.* 처럼 묶어 받을 수 있음
    public String routingKey() {
        return name().toLowerCase().replace('_', '.');
    }
}