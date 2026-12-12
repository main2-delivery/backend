package com.main2.delivery.store.dto.ledger;

import com.main2.delivery.store.service.ledger.AdjustReason;

// [목적] 조정 결과: 얼마나 바뀌었고(delta) 지금 몇인지(stockAfter). 화면은 stockAfter 로 수량 갱신
public record AdjustResponse(
    Long ingredientId,
    Long delta,
    Long stockAfter,
    AdjustReason reason
) {
    
}
