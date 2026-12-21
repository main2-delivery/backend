package com.main2.delivery.customer.dto.voice;

import java.util.List;

// 고객 서버 → ml-python. 가게 목록은 서버가 "이 고객에게 배달 가능한 가게"로 골라서 줌
// menus 가 null 이면 Python 이 필요할 때 /internal/voice/stores/{id}/menus 로 받아 감
public record VoiceAgentRequest(Long userId, String text, Long storeId, List<Store> stores) {

    public record Store(Long storeId, String storeName, List<Menu> menus) {
    }

    public record Menu(Long menuId, String menuName) {
    }
}