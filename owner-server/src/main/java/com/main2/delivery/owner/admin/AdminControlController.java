package com.main2.delivery.owner.admin;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.AdminWeatherResponse;
import com.main2.delivery.owner.client.DeliveryAdminClient;

import lombok.RequiredArgsConstructor;

// 관리자 관제 API (#53): 로봇 실시간 위치 + 배차 방식·날씨(#127) 바꾸기. /api/owner/admin/** 라 관리자만
// 배차 방식은 호출만 넘기는 거라 서비스 없이 클라이언트를 바로 씀 (로직이 생기면 서비스로 뺌)
@RestController
@RequestMapping("/api/owner/admin")
@RequiredArgsConstructor
public class AdminControlController {

    private final AdminRobotSseService adminRobotSseService;
    private final DeliveryAdminClient deliveryAdminClient;

    // 관제 지도: 처음엔 GET /robots 로 전체 위치, 이후 움직임은 여기로 (EventSource, 쿠키 포함)
    @GetMapping(value = "/robots/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter robotStream() {
        return adminRobotSseService.subscribe();
    }

    @GetMapping("/dispatch/strategy")
    public ApiResponse<String> dispatchStrategy() {
        return ApiResponse.ok(deliveryAdminClient.getDispatchStrategy());
    }

    // ?method=NEAREST / HUNGARIAN. 누가 언제 바꿨는지 감사 로그로 남김 (비교 실험 기간 확인용)
    @PutMapping("/dispatch/strategy")
    @AuditLog(action = "DISPATCH_STRATEGY_CHANGE", targetType = "DISPATCH", detail = "#method")
    public ApiResponse<String> changeDispatchStrategy(@RequestParam String method) {
        return ApiResponse.ok(deliveryAdminClient.changeDispatchStrategy(method));
    }

    // 날씨 (#127): 배달 서버 메모리 설정이라 배차 방식과 같은 경로로
    @GetMapping("/weather")
    public ApiResponse<AdminWeatherResponse> weather() {
        return ApiResponse.ok(deliveryAdminClient.getWeather());
    }

    // ?weather=CLEAR / RAIN / SNOW / STORM (수동 고정) / AUTO (기상청 실황). 운행 중지(STORM)까지 바꿀 수 있어서 감사 로그로 남김
    @PutMapping("/weather")
    @AuditLog(action = "WEATHER_CHANGE", targetType = "DISPATCH", detail = "#weather")
    public ApiResponse<AdminWeatherResponse> changeWeather(@RequestParam String weather) {
        return ApiResponse.ok(deliveryAdminClient.changeWeather(weather));
    }
}
