package com.main2.delivery.customer.controller.internal;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.dto.coupon.CouponEventCreateRequest;
import com.main2.delivery.customer.service.coupon.CouponEventService;

import lombok.RequiredArgsConstructor;

// 쿠폰 이벤트 관리 (관리자용, X-Internal-Api-Key로 보호. 관리자 로그인이 생기면 /api/admin 으로 옮김)
@RestController
@RequestMapping("/internal/coupon-events")
@RequiredArgsConstructor
public class InternalCouponController {

    private final CouponEventService couponEventService;

    // [1] 이벤트 등록 → 이벤트 번호
    @PostMapping
    public ApiResponse<Long> create(@RequestBody CouponEventCreateRequest req) {
        return ApiResponse.ok(couponEventService.create(req));
    }

    // [2] Redis 재고를 DB 기준으로 다시 맞춤 → 남은 수량
    @PostMapping("/{eventId}/sync")
    public ApiResponse<Integer> sync(@PathVariable Long eventId) {
        return ApiResponse.ok(couponEventService.sync(eventId));
    }
}