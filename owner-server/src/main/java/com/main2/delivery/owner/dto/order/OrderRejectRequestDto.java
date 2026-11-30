package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

// 주문 거절 요청: { "reason": "재료 소진", "soldoutMenuIds": [101] } (soldoutMenuIds 는 선택, 넣으면 그 메뉴를 품절 처리)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderRejectRequestDto {
    private String reason;
    private List<Long> soldoutMenuIds;
}
