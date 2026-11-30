package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 주문 접수 요청: { "cookingMinutes": 15 }
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderAcceptRequestDto {
    private Integer cookingMinutes;
}
