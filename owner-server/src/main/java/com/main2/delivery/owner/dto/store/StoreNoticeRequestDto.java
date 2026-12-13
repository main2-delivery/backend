package com.main2.delivery.owner.dto.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// 가게 소개·가게 알림 저장 요청 (DUDU-98): { "description": "...", "notice": "..." }
// 빈 문자열(또는 null)이면 지운다(NULL). 소개 500자, 알림 1,000자까지
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreNoticeRequestDto {
    private String description;
    private String notice;
}
