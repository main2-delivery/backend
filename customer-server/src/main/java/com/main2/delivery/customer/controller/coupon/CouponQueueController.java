package com.main2.delivery.customer.controller.coupon;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.coupon.CouponQueueStatus;
import com.main2.delivery.customer.service.coupon.CouponQueueService;

import lombok.RequiredArgsConstructor;

// 선착순 쿠폰 대기열 (COUPON_QUEUE_ENABLED=true 일 때만 생김. 꺼져 있으면 404 → 앱이 바로 발급으로)
@RestController
@RequestMapping("/api/customer/coupon-events/{eventId}/queue")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.coupon.queue.enabled", havingValue = "true")
public class CouponQueueController {

    private final CouponQueueService couponQueueService;

    // 줄 서기
    @PostMapping
    public ApiResponse<CouponQueueStatus> enter(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long eventId) {
        return ApiResponse.ok(couponQueueService.enter(loginUser.id(), eventId));
    }

    // 내 순서·결과 (앱 대기 화면이 0.3초마다 조회)
    @GetMapping
    public ApiResponse<CouponQueueStatus> status(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long eventId) {
        return ApiResponse.ok(couponQueueService.status(loginUser.id(), eventId));
    }
}