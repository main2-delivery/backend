package com.main2.delivery.customer.dto.voice;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// ml-python 응답. 그대로 믿지 않고 VoiceOrderService 가 DB 로 다시 검증
@JsonIgnoreProperties(ignoreUnknown = true)
public record VoiceAgentResult(
        String status,            // PROPOSAL / NEED_ANSWER / NOT_UNDERSTOOD
        Long storeId,
        List<Item> items,
        List<String> unmatched,   // 메뉴를 못 찾은 말 조각
        String question,          // 되묻기·이해 못 함일 때 앱에 보여 줄 말
        String source,            // agent / rules
        String fallbackReason,
        Integer elapsedMs,
        List<Choice> choices) {   // 되묻기 때 고를 가게 후보 (예: 근처 bhc 여러 지점)) {

    public record Item(Long menuId, Integer quantity) {
    }

    public record Choice(Long storeId, String storeName, Integer distanceM) {
    }
}