package com.main2.delivery.store.dto.ledger;

import java.util.List;


public record LedgerPageResponse(
    List<LedgerEntryResponse> items,
    Long nextCursor
) {
    
}
