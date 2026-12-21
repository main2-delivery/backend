package com.main2.delivery.owner.admin.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 고객 행동 로그 한 줄 (#53, #69)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityLogResponse {
    private Long logId;
    private Long userId;
    private String activityType;   // STORE_VIEW, SEARCH, PAYMENT_FAIL ...
    private Long targetId;         // 가게·주문·주소 id (행동 종류에 따라, 없으면 null)
    private String detail;         // 검색어, 에러 코드 등
    private LocalDateTime occurredAt;
}
