package com.main2.delivery.owner.dto.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// 가게 기본 정보 수정 요청 (가게 이름·카테고리·주소). 셋 다 필수
// 지금은 점주가 바로 바꾸고, 관리자 페이지가 생기면 "변경 요청 → 관리자 승인" 으로 바꿀 자리
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreBasicInfoRequestDto {
    private String name;
    private Long categoryId;
    private String address;
}
