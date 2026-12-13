package com.main2.delivery.store.service.inbound;

// [목적] 입고 처리 한 줄 (직접 입고 요청과 발주서 입고가 같은 처리 과정을 쓰려고 공통 모양으로 바꿈)
public record InboundLine(
    Long ingredientId,
    long quantity,
    long amount,
    Long purchaseOrderItemId    // 발주서 입고만, 직접 입고는 null
) {
}
