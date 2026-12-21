package com.main2.delivery.customer.dto.coupon;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.CouponEventEntity;

import lombok.Getter;

// 진행 중인 선착순 이벤트 (홈 배너)
@Getter 
public class CouponEventResponse {
    private final Long eventId;
    private final String name;
    private final int discountAmount;
    private final int minOrderAmount;
    private final int totalQuantity;
    private final int remaining;            // 남은 수량 (Redis)
    private final boolean issued;           // 내가 이미 받았는지
    private final LocalDateTime startsAt;   // 받기 시작 시각
    private final LocalDateTime endsAt;
    private final boolean open;             // 지금 받을 수 있는지 (서버 시각 기준)
    private final boolean notifyRequested;  // 오픈 알림 신청했는지

    public CouponEventResponse(CouponEventEntity event, int remaining, boolean issued,
                               boolean open, boolean notifyRequested){
        this.eventId = event.getId();
        this.name = event.getName();
        this.discountAmount = event.getDiscountAmount();
        this.minOrderAmount = event.getMinOrderAmount();
        this.totalQuantity = event.getTotalQuantity();
        this.remaining = remaining;
        this.issued = issued;
        this.startsAt = event.getStartsAt();
        this.endsAt = event.getEndsAt();
        this.open = open;
        this.notifyRequested = notifyRequested;
    }
}
