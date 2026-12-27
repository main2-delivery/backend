package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

// 오늘 요약 (DUDU-87): 매출은 배달 완료(DELIVERED) 주문의 메뉴 금액. 취소·거절·결제 대기·결제 만료는 빠짐
// "오늘"은 주문 시각(created_at) 기준 한국 시간 0시~다음 날 0시 미만
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderTodaySummaryDto {
    private LocalDate date;
    private long orderCount;        // 오늘 들어온 주문 (결제 대기·결제 만료 제외)
    private long deliveredCount;    // 배달 완료 건수 = 매출로 잡힌 주문 수
    private long salesAmount;       // 접수 이후(접수~배달 완료) 주문의 메뉴 금액 합계 (배달팁·쿠폰 할인 전)
    private long inProgressCount;   // 진행 중(접수 대기~배달 중) 건수 (접수 대기 외에는 매출에 포함)
    private long inProgressAmount;  // 진행 중 주문의 메뉴 금액 합계
    private long canceledCount;     // 고객 취소
    private long rejectedCount;     // 점주 거절
    private long canceledAmount;    // 취소·거절 주문의 메뉴 금액 합계 = 매출에서 빠진 금액 (접수 후 취소되면 매출에서 바로 빠짐)
    private long yesterdayOrderCount;   // 어제 같은 시각까지 주문 수
    private long yesterdaySalesAmount;  // 어제 같은 시각까지 매출
    private OwnerSettlementEstimateDto settlement;   // 예상 입금액 내역 (매출 − 중개·결제 수수료 − 부가세)
    private Integer avgCookMinutes;     // 오늘 조리 완료 주문의 평균 조리 시간(접수 → 조리 완료). 없으면 null
    private List<OwnerOrderHourlyDto> hourly;        // 시간대별 주문 수
    private List<OwnerPopularMenuDto> popularMenus;  // 많이 팔린 메뉴 5개
}
