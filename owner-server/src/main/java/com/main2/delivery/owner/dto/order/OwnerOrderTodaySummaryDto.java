package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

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
    private long yesterdayOrderCount;   // 어제 같은 시각까지 주문 수
    private long yesterdaySalesAmount;  // 어제 같은 시각까지 매출
    private Integer avgCookMinutes;     // 오늘 조리 완료 주문의 평균 조리 시간(접수 → 조리 완료). 없으면 null
    private List<OwnerOrderHourlyDto> hourly;        // 시간대별 주문 수
    private List<OwnerPopularMenuDto> popularMenus;  // 많이 팔린 메뉴 5개
}
