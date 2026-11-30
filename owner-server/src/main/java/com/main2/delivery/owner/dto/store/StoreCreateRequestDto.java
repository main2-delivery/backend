package com.main2.delivery.owner.dto.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// 입점 신청 요청 (categoryId 필수: GET /api/owner/categories 에서 고른 가게 카테고리)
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
}
