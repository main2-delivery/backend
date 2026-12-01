package com.main2.delivery.core.entity;

// 환불 1건의 상태
public enum PaymentCancelStatus {
    REQUESTED,      // 토스에 환불 요청 전-중 (멱등키 저장)
    DONE,           // 환불 완료
    FAILED          // 환불 실패 (재시도 대상)
}
