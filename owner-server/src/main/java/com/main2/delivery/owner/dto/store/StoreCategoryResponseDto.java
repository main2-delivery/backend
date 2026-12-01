package com.main2.delivery.owner.dto.store;

import com.main2.delivery.core.entity.StoreCategoryEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 가게 카테고리 한 줄 (입점 신청 화면의 선택지). 고객 서버 CategoryResponse 와 같은 이름
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreCategoryResponseDto {
    private Long categoryId;
    private String categoryName;

    public static StoreCategoryResponseDto from(StoreCategoryEntity category) {
        return StoreCategoryResponseDto.builder()
                .categoryId(category.getId())
                .categoryName(category.getCategoryName())
                .build();
    }
}
