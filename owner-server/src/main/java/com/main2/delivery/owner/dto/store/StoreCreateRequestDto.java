package com.main2.delivery.owner.dto.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// 입점 신청 요청 (categoryId 필수: GET /api/owner/categories 에서 고른 가게 카테고리)
// 최소주문금액·배달팁도 필수 (0원 이상). 입점하자마자 고객 앱에 보이는 값이라 신청 때 받는다
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreCreateRequestDto {
    private String name;
    private String address;
    private String phone;
    private Long categoryId;
    private String businessNumber;
    private Integer minOrderAmount;
    private Integer deliveryFee;    // 화면 표시는 "배달팁"
}
