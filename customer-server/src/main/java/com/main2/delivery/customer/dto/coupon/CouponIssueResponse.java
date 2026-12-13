package com.main2.delivery.customer.dto.coupon;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.UserCouponEntity;

import lombok.Getter;

@Getter 
public class CouponIssueResponse {
    private final Long couponId;
    private final Long eventId;
    private final String name;
    private final int discountAmount;
    private final int minOrderAmount;
    private final LocalDateTime expiresAt;

    public CouponIssueResponse(UserCouponEntity coupon){
        this.couponId = coupon.getId();
        this.eventId = coupon.getEvent().getId();
        this.name = coupon.getEvent().getName();
        this.discountAmount = coupon.getEvent().getDiscountAmount();
        this.minOrderAmount = coupon.getEvent().getMinOrderAmount();
        this.expiresAt = coupon.getExpiresAt();
    }
}
