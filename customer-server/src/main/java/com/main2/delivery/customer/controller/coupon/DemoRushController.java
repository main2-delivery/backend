package com.main2.delivery.customer.controller.coupon;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.dto.coupon.DemoRushStatus;
import com.main2.delivery.customer.service.coupon.DemoRushService;

import lombok.RequiredArgsConstructor;

// 시연용 "1,000명 동시 접속" (DEMO_RUSH_ENABLED=true 일 때만 생김. 꺼져 있으면 이 API 자체가 없음)
@RestController
@RequestMapping("/api/customer/coupon-events/demo-rush")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.coupon.demo-rush.enabled", havingValue = "true")
public class DemoRushController {

    private final DemoRushService demoRushService;

    // 시연 이벤트 만들고 가상 999명 출발
    @PostMapping
    public ApiResponse<DemoRushStatus> start() {
        return ApiResponse.ok(demoRushService.start());
    }

    // 진행 상황 (앱 대기 화면이 0.2초마다 조회)
    @GetMapping("/{eventId}")
    public ApiResponse<DemoRushStatus> status(@PathVariable Long eventId) {
        return ApiResponse.ok(demoRushService.status(eventId));
    }
}