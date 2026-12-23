package com.main2.delivery.store.service.autoorder;

// [목적] 재고가 줄었다는 신호 (주문 차감, 사유 있는 조정·실사로 감소). 커밋된 뒤 자동 발주를 확인하는 데 씀 (DUDU-42)
public record StockLoweredEvent(Long storeId, String schemaName) {
}
