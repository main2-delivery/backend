package com.main2.delivery.delivery.controller.internal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.delivery.dispatch.DispatchMethod;
import com.main2.delivery.delivery.dispatch.DispatchSettings;

import lombok.RequiredArgsConstructor;

// 업주 서버 관리자 화면 → 배달 서버 설정 바꾸기 (#53). 공유 키는 InternalApiKeyFilter가 검사
// /api/delivery/dispatch/strategy 는 배달 서버 토큰이 있어야 해서 업주 서버가 못 부름 → 서버끼리 쓰는 주소를 따로 엶
// 배차 방식은 배달 서버 메모리(DispatchSettings)에 있어서 DB로 못 바꾸고 여기를 거쳐야 함
// REST인 이유: 관리자 화면이 결과(바뀐 값 / 실패)를 바로 받아야 하는 명령이라. 배달 서버가 여러 대가 되면 Redis 저장 + Pub/Sub로
@RestController
@RequestMapping("/internal/admin")
@RequiredArgsConstructor
public class InternalAdminController {

    private final DispatchSettings dispatchSettings;

    @GetMapping("/dispatch/strategy")
    public ApiResponse<String> dispatchStrategy() {
        return ApiResponse.ok(dispatchSettings.getMethod().name());
    }

    // ?method=HUNGARIAN. 없는 이름이면 400 (enum 변환 실패)
    @PutMapping("/dispatch/strategy")
    public ApiResponse<String> changeDispatchStrategy(@RequestParam DispatchMethod method) {
        dispatchSettings.setMethod(method);
        return ApiResponse.ok(method.name());
    }
}
