package com.main2.delivery.store.repository;

import java.time.LocalDateTime;

import com.main2.delivery.store.service.ledger.LedgerType;

public record LedgerSearch(
    Long ingredientId,
    LedgerType type,
    LocalDateTime fromInclusive,    // 이 시각 이후 (포함)
    LocalDateTime toExclusive,      // 이 시각 전 (미포함)
    Long before,
    int limit
) {
    
}
