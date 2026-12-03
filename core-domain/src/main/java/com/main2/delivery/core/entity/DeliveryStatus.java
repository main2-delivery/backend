package com.main2.delivery.core.entity;

// 배달 상태 (#-101). 주문 상태와의 관계:
// WAITING·ASSIGNED → 주문 COOKED 그대로 / DELIVERING → 주문 DELIVERING / DELIVERED → 주문 DELIVERED
public enum DeliveryStatus {
    WAITING,     // 배차 대기 (조리 완료 받음, 로봇 없음)
    ASSIGNED,    // 로봇 배정 (가게로 가는 중)
    DELIVERING,  // 음식 싣고 출발 (고객에게 가는 중)
    DELIVERED    // 배달 완료
}