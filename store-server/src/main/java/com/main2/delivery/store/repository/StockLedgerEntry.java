package com.main2.delivery.store.repository;

import com.main2.delivery.store.service.ledger.AdjustReason;
import com.main2.delivery.store.service.ledger.LedgerType;

// [목적] 원장에 새로 쓸 한 줄. 종류마다 채우는 칸이 달라서, 종류별 만드는 메서드로만 만든다
public record StockLedgerEntry(
    Long ingredientId,
    LedgerType type,
    Long delta,
    Long stockAfter,
    AdjustReason reason,    // ADJUST 만
    Long inboundId, // INBOUND 만
    Long orderId    // DEDUCT, RESTORE 만
) {
    public static StockLedgerEntry initial(Long ingredientId, long stock){
        // [목적] 재료 첫 등록: 처음 수량만큼 + , 직후 수량 = 처음 수량
        return new StockLedgerEntry(ingredientId, LedgerType.INITIAL, stock, stock, null, null, null);
    }

    // [목적] 조정: 차이 (+/-, 0도 가능) + 사유
    public static StockLedgerEntry adjust(Long ingredientId, long delta, long stockAfter, AdjustReason reason){
        return new StockLedgerEntry(ingredientId, LedgerType.ADJUST, delta, stockAfter, reason, null, null);
    }

    // [목적] 입고: 받은 양만큼 + , 어느 입고(송장)인지
    public static StockLedgerEntry inbound(Long ingredientId, long quantity, long stockAfter, Long inboundId){
        return new StockLedgerEntry(ingredientId, LedgerType.INBOUND, quantity, stockAfter, null, inboundId, null);
    }

    // [목적] 주문 차감: 쓴 양만큼 - , 어느 주문인지 (재고가 모자라면 stockAfter 가 마이너스일 수 있음)
    public static StockLedgerEntry deduct(Long ingredientId, long quantity, long stockAfter, Long orderId){
        return new StockLedgerEntry(ingredientId, LedgerType.DEDUCT, -quantity, stockAfter, null, null, orderId);
    }
}
