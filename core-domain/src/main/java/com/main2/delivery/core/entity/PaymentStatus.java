package com.main2.delivery.core.entity;

// 결제 상태 (토스 결제 상태를 우리 흐름에 맞게 줄임)
public enum PaymentStatus {
    READY,              // 결제창 열기 전 저장 (금액 고정)
    CONFIRMING,         // 우리 서버가 토스에 승인 요청 중 (동시에 들어온 두 번째 승인 요청을 막는 표시)
    DONE,               // 승인 완료
    PARTIAL_CANCELED,   // 일부 환불
    CANCELED,           // 전액 환불
    EXPIRED,           // 결제 시간(15분) 안에 승인 안 됨 → 주문도 PAYMENT_EXPIRED (DUDU-103)
    FAILED              // 승인 실패 (주문은 결제대기 그대로 -> 다시 결제 가능)
}
