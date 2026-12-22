package com.main2.delivery.core.entity;

// 주문을 누가 접수했나 (DUDU-68)
public enum CookingAcceptKind {
    MANUAL,   // 점주가 직접
    AUTO      // 바쁨 모드 자동 수락
}
