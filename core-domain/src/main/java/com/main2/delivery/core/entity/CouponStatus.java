package com.main2.delivery.core.entity;

// 받은 쿠폰 상태 (DUDU-41). 만료는 상태가 아니라 expires_at 으로 판단
public enum CouponStatus {
    ISSUED,   // 사용 전
    USED      // 주문에 사용 (주문이 취소·거절·결제 만료되면 ISSUED 로 복구)
}