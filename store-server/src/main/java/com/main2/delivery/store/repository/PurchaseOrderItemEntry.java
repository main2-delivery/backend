package com.main2.delivery.store.repository;

// [목적] 새로 저장할 발주 품목 (거래처 연결에서 복사한 포장·가격 + 주문 개수)
public record PurchaseOrderItemEntry(
    Long ingredientId,
    String packName,
    long packQty,
    long packPrice,
    long packCount,
    long orderedQty
) {
    // [목적] 이 품목 예상 금액 = 포장 가격 × 개수 (넘치면 ArithmeticException)
    public long lineAmount(){
        return Math.multiplyExact(packPrice, packCount);
    }
}
