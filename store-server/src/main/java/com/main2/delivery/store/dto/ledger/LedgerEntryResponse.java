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
    Long inboundId,     // 입고 줄이면 입고 번호, 아니면 null
    Long orderId,       // 주문 차감·복원 줄이면 주문 번호, 아니면 null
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
            row.inboundId(),
            row.orderId(),
            row.createdAt());
    }
    
}
