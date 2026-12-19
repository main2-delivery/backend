package com.main2.delivery.owner.dto.sales;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

// 매출 리포트의 기간 한 칸 (하루·한 주·한 달). 매출이 없는 칸도 0으로 채워서 내려감
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesPeriodRowDto {
    private LocalDate periodStart;      // 칸의 첫날 (주 = 월요일, 월 = 1일. 조회 시작일보다 앞이면 조회 시작일)
    private LocalDate periodEnd;        // 칸의 마지막 날 (조회 종료일을 넘지 않음)
    private long orderCount;            // 배달 완료 주문 수
    private long salesAmount;           // 매출 (배달 완료 주문의 메뉴 금액)
    private long averageOrderAmount;    // 객단가 = 매출 ÷ 주문 수 (주문이 없으면 0)
}
