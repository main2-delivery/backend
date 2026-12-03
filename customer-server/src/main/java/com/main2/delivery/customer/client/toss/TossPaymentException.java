package com.main2.delivery.customer.client.toss;

import lombok.Getter;

// 토스가 4xx, 5xx로 응답했을 때 (본문: {"code": "...", "message": "..."})
@Getter 
public class TossPaymentException extends RuntimeException{
    private final int httpStatus;
    private final String code;      // ex: REJECT_CARD_PAYMENT
    private final String raw;       // 응답 원문 (pg_response 저장용)

    public TossPaymentException(int httpStatus, String code, String message, String raw){
        super(message);         // 토스가 준 사용자용 메세지
        this.httpStatus = httpStatus;
        this.code = code;
        this.raw = raw;
    }

    // 실패가 확정된 거절인지 (카드 거절-한도 초과 등) -> 결제 FAILED
    public boolean isConfirmedFailure(){
        return httpStatus >= 400 && httpStatus < 500 && httpStatus != 401 && httpStatus != 403;
    }

    // 우리 키-설정 문제인지 -> 고객탓x
    public boolean isOurConfigError(){
        return httpStatus == 400 || httpStatus == 403;
    }
}
