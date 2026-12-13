package com.main2.delivery.store.dto.inbound;

import java.util.List;

// [목적] 입고 목록 한 화면. nextCursor 가 있으면 before=nextCursor 로 다음 화면, null 이면 끝
public record InboundPageResponse(
    List<InboundSummaryResponse> items,
    Long nextCursor
) {
}
