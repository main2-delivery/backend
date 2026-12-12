package com.main2.delivery.store.service.ledger;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter 
@RequiredArgsConstructor 
public enum LedgerType {
    INITIAL("최초등록"),
    ADJUST("조정"),
    INBOUND("입고"),
    DEDUCT("주문 차감"),
    RESTORE("주문 취소 복원");

    private final String label;
}
