package com.main2.delivery.customer.dto.coupon;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter 
@Setter 
@NoArgsConstructor 
public class CouponEventCreateRequest {
    private String name;
    private int discountAmount;
    private int minOrderAmount;
    private int totalQuantity;
    private int validDays = 7;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
}
