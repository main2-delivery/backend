package com.main2.delivery.core.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 결제 대사에서 찾는 불일치 종류
// autoFixable: 스케줄러가 자동으로 고치는 종류인지 (오래 남아 있으면 스케줄러가 못 고친 것)
@Getter 
@RequiredArgsConstructor 
public enum ReconciliationType {
    REFUND_MISSING("돈은 받았는데 주문이 취소·거절·만료됨 (환불 안 됨)", true),
    REFUND_GAVE_UP("환불 실패가 최대 횟수에 도달해 자동 재시도 중단", false),
    CONFIRM_STUCK("승인 중(CONFIRMING)으로 오래 멈춤", true),
    REFUND_STUCK("환불 요청(REQUESTED)으로 오래 멈춤", true),
    UNPAID_ORDER_ACTIVE("결제 안 된 주문이 접수·조리·배달 중", false),
    REFUNDED_ORDER_ACTIVE("환불된 결제의 주문이 접수·조리·배달 중", false),
    BALANCE_MISMATCH("잔액이 결제 금액 - 환불 금액과 다름", false),
    TOSS_MISMATCH("우리 DB와 토스의 결제 상태·잔액이 다름", false);

    private final String description;
    private final boolean autoFixable;
}