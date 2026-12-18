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
    NIGHT_PUSH_REQUIRES_MARKETING(HttpStatus.BAD_REQUEST, "야간 혜택 알림은 혜택 알림에 먼저 동의해야 해요."),
    NICKNAME_INVALID(HttpStatus.BAD_REQUEST, "닉네임은 2~20자예요."),
    PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "지금 비밀번호가 맞지 않아요."),
    PASSWORD_SAME_AS_CURRENT(HttpStatus.BAD_REQUEST, "지금 비밀번호와 다른 비밀번호를 입력해 주세요.");

    private final HttpStatus status;
    private final String message;
}
