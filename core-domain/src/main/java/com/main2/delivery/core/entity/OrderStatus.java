package com.main2.delivery.core.entity;

public enum OrderStatus {
    PAYMENT_PENDING, // 결제대기 (주문 저장 ~ 토스 승인 전). 업주·고객 내역에 안 보임
    PAYMENT_EXPIRED, // 결제 시간(15분) 초과로 끝난 주문
    PENDING,     // 접수 대기
    ACCEPTED,    // 접수
    COOKING,     // 조리 중
    COOKED,      // 조리 완료
    DELIVERING,  // 배달 중
    DELIVERED,   // 배달 완료
    REJECTED,    // 점주 거절
    CANCELED     // 고객 취소
}
