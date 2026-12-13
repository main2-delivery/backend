package com.main2.delivery.store.repository;

import java.time.LocalDateTime;

// [목적] 입고 목록 조건 (원장 조회와 같은 방식). null 인 칸은 조건에서 뺌. 기간은 받은 시각(received_at) 기준
public record InboundSearch(
    Long supplierId,
    LocalDateTime fromInclusive,
    LocalDateTime toExclusive,
    Long before,
    int limit
) {
}
