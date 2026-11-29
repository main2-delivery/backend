package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 오늘 요약의 시간대별 주문 수 한 칸 (주문이 있는 시간만)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderHourlyDto {
    private int hour;       // 0~23
    private long count;

    public static OwnerOrderHourlyDto from(Object[] row) {
        return OwnerOrderHourlyDto.builder()
                .hour(((Number) row[0]).intValue())
                .count(((Number) row[1]).longValue())
                .build();
    }
}
