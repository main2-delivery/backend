package com.main2.delivery.owner.dto.sales;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 매출 리포트의 메뉴 한 줄. 이름은 주문 시점 이름(order_item.menu_name)이라 메뉴가 지워져도 집계됨
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesMenuDto {
    private int rank;           // 1부터 (많이 팔린 순)
    private String name;
    private long quantity;      // 판매 수량
    private long salesAmount;   // 판매 금액 (단가 × 수량)

    public static SalesMenuDto of(int rank, Object[] row) {
        return SalesMenuDto.builder()
                .rank(rank)
                .name((String) row[0])
                .quantity(((Number) row[1]).longValue())
                .salesAmount(((Number) row[2]).longValue())
                .build();
    }
}
