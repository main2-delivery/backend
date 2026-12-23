package com.main2.delivery.store.service.correction;

// [목적] 실사 저장이 끝났다는 신호 (같은 서버 안 이벤트). 커밋된 뒤에 보정 계산을 따로(비동기) 시작하는 데 씀
public record StocktakeSavedEvent(Long storeId, String schemaName, Long ingredientId) {
}
