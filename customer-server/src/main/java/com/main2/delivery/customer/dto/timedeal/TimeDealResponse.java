package com.main2.delivery.customer.dto.timedeal;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.TimeDealEntity;

import lombok.Getter;

// 남은 수량은 보내지 않음 (상태만)
@Getter
public class TimeDealResponse {
    private Long dealId;
    private String brandKeyword;
    private String menuKeyword;
    private int discountPercent;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
    private String status;      // WAITING(시작 전) / OPEN(진행 중) / SOLD_OUT(마감)

    public TimeDealResponse(TimeDealEntity deal, String status) {
        this.dealId = deal.getId();
        this.brandKeyword = deal.getBrandKeyword();
        this.menuKeyword = deal.getMenuKeyword();
        this.discountPercent = deal.getDiscountPercent();
        this.startsAt = deal.getStartsAt();
        this.endsAt = deal.getEndsAt();
        this.status = status;
    }
}