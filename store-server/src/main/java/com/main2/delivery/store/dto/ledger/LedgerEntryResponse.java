package com.main2.delivery.store.dto.ledger;

import java.time.LocalDateTime;

import com.main2.delivery.store.repository.LedgerRow;

public record LedgerEntryResponse(
    Long ledgerId,
    Long ingredientId,
    String ingredientName,
    String unit,
    String type,
    String typeLabel,
    long delta,
    long stockAfter,
    String reason,
    String reasonLabel,
    LocalDateTime createdAt
) {
    public static LedgerEntryResponse from(LedgerRow row){
        return new LedgerEntryResponse(
            row.ledgerId(), 
            row.ingredientId(), 
            row.ingredientName(), 
            row.unit(), 
            row.type().name(), 
            row.type().getLabel(), 
            row.delta(), 
            row.stockAfter(), 
            row.reason() == null ? null : row.reason().name(), 
            row.reason() == null ? null : row.reason().getLabel(), 
            row.createdAt());
    }
    
}
