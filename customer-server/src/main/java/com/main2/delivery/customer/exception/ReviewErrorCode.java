package com.main2.delivery.customer.exception;

import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ReviewErrorCode implements ErrorCode {

    REVIEW_ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    REVIEW_ORDER_NOT_DELIVERED(HttpStatus.BAD_REQUEST, "배달 완료된 주문만 리뷰를 쓸 수 있습니다."),
    REVIEW_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 리뷰를 쓴 주문입니다."),
    REVIEW_NOT_FOUND(HttpStatus.NOT_FOUND, "리뷰를 찾을 수 없습니다."),
    REVIEW_INVALID_RATING(HttpStatus.BAD_REQUEST, "별점은 1~5점 사이로 선택해주세요.");

    private final HttpStatus status;
    private final String message;
}