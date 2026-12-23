package com.main2.delivery.store.dto.ledger;

import java.util.Map;

// 오늘 주문 차감 요약 (재고 현황 화면). orderCount: 오늘 재료가 빠진 주문 수, used: 재료 번호 → 오늘 쓴 양 (차감 − 되돌림)
public record TodayUsageResponse(
    long orderCount,
    Map<Long, Long> used
) {
}
