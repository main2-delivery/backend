package com.main2.delivery.customer.exception;

import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 마이 페이지 (알림 설정 / 프로필)
@Getter
@RequiredArgsConstructor
public enum MyPageErrorCode implements ErrorCode{
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원 정보를 찾을 수 없습니다."),
    NIGHT_PUSH_REQUIRES_MARKETING(HttpStatus.BAD_REQUEST, "야간 혜택 알림은 혜택 알림에 먼저 동의해야 해요.");

    private final HttpStatus status;
    private final String message;
}
