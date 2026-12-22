package com.main2.delivery.store.dto.ledger;

import java.util.List;

// 기간 원장 (장부형): 기간 안 기록 전부(오래된 순) + 재료 하나를 골랐을 때 기초·기말
public record LedgerPeriodResponse(
    Long opening,       // 기초: 기간 시작 직전 재고. 재료를 안 골랐으면 null (여러 재료가 섞여 의미 없음)
    Long closing,       // 기말: 기간 끝 시점 재고. 재료를 안 골랐으면 null
    List<LedgerEntryResponse> items,
    boolean truncated   // 상한을 넘어 잘렸으면 true → 화면에서 기간을 줄이라고 안내
) {

}
