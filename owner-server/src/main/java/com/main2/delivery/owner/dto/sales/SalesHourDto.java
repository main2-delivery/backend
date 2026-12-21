package com.main2.delivery.owner.dto.sales;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 매출 리포트의 시간대 한 칸. 0~23시 24칸을 모두 내려 줌 (주문이 없는 시간은 0)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesHourDto {
    private int hour;           // 0~23 (주문 시각 기준)
    private long orderCount;
    private long salesAmount;
}
