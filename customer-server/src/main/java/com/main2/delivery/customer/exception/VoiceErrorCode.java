package com.main2.delivery.customer.exception;

import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 음성 주문
@Getter
@RequiredArgsConstructor
public enum VoiceErrorCode implements ErrorCode {

    VOICE_AGENT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "음성 주문을 지금 처리할 수 없어요. 잠시 뒤 다시 말해 주세요."),
    VOICE_RESULT_INVALID(HttpStatus.BAD_GATEWAY, "음성 주문 결과를 확인하지 못했어요. 다시 말해 주세요."),
    VOICE_STORE_NOT_DELIVERABLE(HttpStatus.BAD_REQUEST, "지금 주소로 배달할 수 없는 가게예요.");

    private final HttpStatus status;
    private final String message;
}