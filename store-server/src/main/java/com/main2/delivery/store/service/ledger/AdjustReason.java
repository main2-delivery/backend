package com.main2.delivery.store.service.ledger;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter 
@RequiredArgsConstructor 
public enum AdjustReason {
    DISPOSAL("폐기"),
    LOSS("분실·파손"),
    STOCKTAKE("실사 오차"),
    OTHER("기타");

    private final String label;
}
