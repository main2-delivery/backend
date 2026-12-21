package com.main2.delivery.customer.exception;

import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 타임딜 (DUDU-113)
@Getter
@RequiredArgsConstructor
public enum TimeDealErrorCode implements ErrorCode {

    TIMEDEAL_NOT_FOUND(HttpStatus.NOT_FOUND, "타임딜을 찾을 수 없습니다."),
    TIMEDEAL_INVALID(HttpStatus.BAD_REQUEST, "타임딜 정보가 올바르지 않습니다."),
    TIMEDEAL_PERIOD_OVERLAP(HttpStatus.CONFLICT, "다른 타임딜과 시간이 겹칩니다."),
    TIMEDEAL_NOT_OPEN(HttpStatus.BAD_REQUEST, "지금은 타임딜 시간이 아니에요. 다시 주문해 주세요."),
    TIMEDEAL_NOT_TARGET(HttpStatus.BAD_REQUEST, "타임딜 대상 가게·메뉴가 아닙니다."),
    TIMEDEAL_SOLD_OUT(HttpStatus.CONFLICT, "타임딜이 마감되어 금액이 변경됐어요. 다시 주문해 주세요."),
    TIMEDEAL_ALREADY_BOUGHT(HttpStatus.CONFLICT, "이번 타임딜에 이미 참여했어요. "),
    TIMEDEAL_NOT_READY(HttpStatus.SERVICE_UNAVAILABLE, "타임딜 준비 중입니다. 잠시 후 다시 시도해 주세요."),
    // 타임딜 주문에는 쿠폰을 같이 쓸 수 없음 (DUDU-113 후속)
    TIMEDEAL_WITH_COUPON(HttpStatus.BAD_REQUEST, "타임딜 주문에는 쿠폰을 쓸 수 없어요. 쿠폰을 제외하고 다시 주문해 주세요.");

    private final HttpStatus status;
    private final String message;
}