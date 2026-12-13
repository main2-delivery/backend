package com.main2.delivery.customer.controller.coupon;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.coupon.MyCouponResponse;
import com.main2.delivery.customer.service.coupon.CouponQueryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/coupons")
@RequiredArgsConstructor
public class MyCouponController {

    private final CouponQueryService couponQueryService;

    // 내 쿠폰함 (쓸 수 있는 것 먼저)
    @GetMapping
    public ApiResponse<List<MyCouponResponse>> myCoupons(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(couponQueryService.myCoupons(loginUser.id()));
    }
}