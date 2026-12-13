package com.main2.delivery.delivery.exception;

import org.flywaydb.core.api.callback.Error;
import org.springframework.boot.micrometer.observation.autoconfigure.ObservationProperties.Http;
import org.springframework.http.HttpStatus;

import com.main2.delivery.common.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 배달 서버 에러 코드 (공통 코드는 common 의 CommonErrorCode 사용)
// 메시지는 화면에 그대로 보여 줄 문장: 존댓말 + 마침표 (docs/api-response.md 3장)
@Getter 
@RequiredArgsConstructor 
public enum DeliveryErrorCode implements ErrorCode {

    DELIVERY_NOT_FOUND(HttpStatus.NOT_FOUND, "배달 정보를 찾을 수 없습니다."),
    DELIVERY_INVALID_TRANSITION(HttpStatus.CONFLICT, "지금 배달 단계에서는 할 수 없는 요청입니다."),
    ROBOT_NOT_FOUND(HttpStatus.NOT_FOUND, "로봇을 찾을 수 없습니다."),
    ROBOT_NOT_IDLE(HttpStatus.CONFLICT, "다른 배달을 하고 있는 로봇입니다.");

    private final HttpStatus status;
    private final String message;

}
