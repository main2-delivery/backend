package com.main2.delivery.customer.controller.coupon;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.coupon.CouponEventResponse;
import com.main2.delivery.customer.dto.coupon.CouponIssueResponse;
import com.main2.delivery.customer.service.coupon.CouponIssueService;
import com.main2.delivery.customer.service.coupon.CouponNotifyService;
import com.main2.delivery.customer.service.coupon.CouponQueryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/coupon-events")
@RequiredArgsConstructor
public class CouponController {

    private final CouponIssueService couponIssueService;
    private final CouponQueryService couponQueryService;
    private final CouponNotifyService couponNotifyService;

    // 선착순 쿠폰 받기 → 200 / 409(이미 받음) / 410(소진)
    @UserActivity(type = ActivityType.COUPON_ISSUE, targetId = "#eventId")
    @PostMapping("/{eventId}/issue")
    public ApiResponse<CouponIssueResponse> issue(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long eventId) {
        return ApiResponse.ok(couponIssueService.issue(loginUser.id(), eventId));
    }

    // 진행 중인 선착순 이벤트 (홈 배너)
    @GetMapping
    public ApiResponse<List<CouponEventResponse>> openEvents(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(couponQueryService.openEvents(loginUser.id()));
    }

    // 오픈 알림 신청 (시작 전 + 혜택 알림 동의자만. 동의 안 했으면 409 COUPON_NOTIFY_CONSENT_REQUIRED)
    @PostMapping("/{eventId}/notify")
    public ApiResponse<Void> requestNotify(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long eventId) {
        couponNotifyService.subscribe(loginUser.id(), eventId);
        return ApiResponse.ok();
    }

    // 오픈 알림 취소
    @DeleteMapping("/{eventId}/notify")
    public ApiResponse<Void> cancelNotify(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long eventId) {
        couponNotifyService.unsubscribe(loginUser.id(), eventId);
        return ApiResponse.ok();
    }
}