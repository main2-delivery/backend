package com.main2.delivery.owner.dto.sales;

import com.main2.delivery.owner.dto.order.OwnerSettlementEstimateDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

// 기간별 매출 리포트 (DUDU-94). 매출 기준은 오늘 요약(DUDU-87)과 같음: 배달 완료 주문의 메뉴 금액, 주문 시각 기준
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesReportDto {
    private String unit;                // day / week / month
    private LocalDate from;
    private LocalDate to;
    private long totalOrderCount;       // 기간 전체 배달 완료 주문 수
    private long totalSalesAmount;      // 기간 전체 매출
    private long averageOrderAmount;    // 기간 전체 객단가
    private OwnerSettlementEstimateDto settlement;   // 기간 전체 매출의 예상 입금액
    private List<SalesPeriodRowDto> rows;            // 날짜 순
}
