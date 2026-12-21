package com.main2.delivery.customer.dto.voice;

import java.util.List;

import com.main2.delivery.customer.dto.voice.VoiceAgentResult.Choice;

// 앱 확인 화면용 장바구니 초안. 이름·가격은 DB 값
public record VoiceParseResponse(
        String status,
        Long storeId,
        String storeName,
        List<Item> items,
        int menuAmount,           // 메뉴 합계 (배달팁·할인 제외)
        List<String> unmatched,
        String question,
        String source,
        List<Choice> choices) {   // NEED_ANSWER 일 때 앱이 버튼으로 보여 줄 가게 후보) {

    public record Item(Long menuId, String menuName, int price, int quantity, int amount) {
    }

    public record Choice(Long storeId, String storeName, Integer distanceM) {
    }
}