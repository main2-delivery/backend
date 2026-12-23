package com.main2.delivery.store.repository;

import java.time.LocalDateTime;
import java.util.Map;

// [목적] 실사 구간 한 줄 (같은 재료를 센 날 ~ 다음 센 날). intervalId 는 저장 전이면 null
//  actualUsage = startStock + inbound − explained − endStock, sold = {menuId: 구간 안 판매 수}
public record StocktakeInterval(
    Long intervalId,
    Long ingredientId,
    Long startLedgerId,
    Long endLedgerId,
    LocalDateTime startAt,
    LocalDateTime endAt,
    Long startStock,
    Long endStock,
    Long inbound,
    Long explained,
    Long actualUsage,
    Map<Long, Long> sold
) {
}
