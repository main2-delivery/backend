package com.main2.delivery.customer.dto.coupon;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.UserCouponEntity;

import lombok.Getter;

// 쿠폰함 1장
@Getter
public class MyCouponResponse {
    private final Long couponId;
    private final String name;
    private final int discountAmount;
    private final int minOrderAmount;
    private final String status;            // ISSUED / USED    
    private final LocalDateTime expiresAt;
    private final boolean usable;           // 지금 쓸 수 있는지 (ISSUED + 만료 전)

    public  MyCouponResponse(UserCouponEntity coupon, LocalDateTime now){
        this.couponId = coupon.getId();
        this.name = coupon.getEvent().getName();
        this.discountAmount = coupon.getEvent().getDiscountAmount();
        this.minOrderAmount = coupon.getEvent().getMinOrderAmount();
        this.status = coupon.getStatus().name();
        this.expiresAt = coupon.getExpiresAt();
        this.usable = coupon.isUsable(now);
    }
}
