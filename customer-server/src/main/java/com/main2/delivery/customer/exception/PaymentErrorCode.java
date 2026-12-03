package com.main2.delivery.customer.exception;

import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PaymentErrorCode implements ErrorCode {

    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "결제 정보를 찾을 수 없습니다."),
    PAYMENT_AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST, "결제 금액이 주문 금액과 다릅니다."),
    PAYMENT_ALREADY_DONE(HttpStatus.CONFLICT, "이미 결제가 완료된 주문입니다."),
    PAYMENT_NOT_PAYABLE(HttpStatus.CONFLICT, "결제할 수 없는 주문입니다."),
    PAYMENT_IN_PROGRESS(HttpStatus.CONFLICT, "결제 승인이 진행 중입니다. 잠시 후 확인해주세요."),
    PAYMENT_ORDER_CHANGED(HttpStatus.CONFLICT, "주문 내용이 바뀌었습니다. 장바구니를 확인하고 다시 주문해주세요."),
    PAYMENT_CONFIRM_FAILED(HttpStatus.BAD_REQUEST, "결제 승인에 실패했습니다."),
    PAYMENT_PG_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "결제사 응답이 늦어지고 있습니다. 잠시 후 다시 시도해주세요."),
    PAYMENT_PG_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "결제 처리 중 오류가 발생했습니다."),
    RECONCILIATION_NOT_FOUND(HttpStatus.NOT_FOUND, "대사 기록을 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String message;
}