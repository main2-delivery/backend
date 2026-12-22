package com.main2.delivery.core.entity;

// 가게 주방 모드 (DUDU-119). 점주 웹 주문판 위에서 하나 고름
public enum KitchenMode {
    MANUAL,   // 기본: 추천 시간만, 점주가 직접 접수
    AUTO,     // 자동 접수: P50 기준 5초 뒤 자동 접수, 60분 초과는 점주가 직접
    BUSY      // 바쁨: P75 기준 5초 뒤 자동 접수, 주문 폭주(조리 중 10건 이상·P75 60분 초과)는 10초 뒤 자동 거절
}
