package com.main2.delivery.store.service.autoorder;

import java.util.List;

// [목적] 자동 발주를 확인할 재료가 생겼다는 신호. 커밋된 뒤 비동기로 처리 (DUDU-42)
//  보내는 곳 (모두 "이 재료가 안전재고 밑이 됐을 수 있다"):
//   - 주문 차감·실사 조정: 재고가 안전재고 위에서 밑으로 떨어진 재료
//   - 안전재고 수정: 올린 결과 재고가 안전재고 밑이 된 재료
//   - 확정 발주서 취소: 그 발주서 재료 (오고 있는 양이 줄어듦)
//  받는 쪽이 (재고 + 오고 있는 양) < 안전재고 인지 다시 확인한 뒤에만 계산한다
public record AutoOrderCheckEvent(Long storeId, String schemaName, List<Long> ingredientIds) {
}
