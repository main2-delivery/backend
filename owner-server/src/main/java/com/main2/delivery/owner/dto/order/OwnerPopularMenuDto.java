package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 오늘 요약의 인기 메뉴 한 줄 (매출로 치는 주문만, 주문 시점 메뉴 이름 기준)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerPopularMenuDto {
    private String name;
    private long count;     // 판매 수량
    private long amount;    // 판매 금액 (단가 × 수량)

    public static OwnerPopularMenuDto from(Object[] row) {
        return OwnerPopularMenuDto.builder()
                .name((String) row[0])
                .count(((Number) row[1]).longValue())
                .amount(((Number) row[2]).longValue())
                .build();
    }
}
