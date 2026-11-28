package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

// 오늘 요약: 매출은 접수(ACCEPTED 이후) 기준. 취소·거절·대기 주문은 매출에서 빠짐
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderTodaySummaryDto {
    private LocalDate date;
    private long orderCount;        // 오늘 들어온 주문 전체
    private long salesAmount;       // 접수된 주문의 결제 금액 합계 (배달팁 포함)
    private long canceledCount;     // 고객 취소
    private long rejectedCount;     // 점주 거절
}
