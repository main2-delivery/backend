package com.main2.delivery.customer.service.deliveryfee;

// 배탈팁 할증 단계
public enum SurgeLevel {
    DISCOUNT,   // 로봇이 넉넉해서 할인
    NORMAL,     // 기본 배달팁
    SURGE,      // 주문이 물려서 할증
    NO_ROBOT    // 근처 대기 로봇 0대 -> 상한 할증 + 배달 지연 안내
}
