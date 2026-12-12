package com.main2.delivery.store.repository;

import java.time.LocalDateTime;

import com.main2.delivery.store.service.ledger.AdjustReason;
import com.main2.delivery.store.service.ledger.LedgerType;

public record LedgerRow(
    Long ledgerId,
    Long ingredientId,
    String ingredientName,
    String unit,
    LedgerType type,
    long delta,
    long stockAfter,
    AdjustReason reason,
    LocalDateTime createdAt
) {
    
}
