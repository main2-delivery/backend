package com.main2.delivery.customer.exception;

import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 선착순 쿠폰
@Getter 
@RequiredArgsConstructor 
public enum CouponErrorCode implements ErrorCode{

    COUPON_EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "쿠폰 이벤트를 찾을 수 없습니다."),
    COUPON_EVENT_CLOSED(HttpStatus.BAD_REQUEST, "지금은 쿠폰을 받을 수 있는 기간이 아닙니다."),
    COUPON_ALREADY_ISSUED(HttpStatus.CONFLICT, "이미 받은 쿠폰입니다."),
    COUPON_SOLD_OUT(HttpStatus.GONE, "쿠폰이 모두 소진되었습니다.");

    private final HttpStatus status;
    private final String message;
}
