package com.main2.delivery.customer.dto.voice;

import java.util.List;

// ml-python 에이전트용 근처 검색 결과 하나: 배달 가능한 가게 + 말한 메뉴와 일치한 메뉴 이름 (가까운 순)
public record VoiceNearbyStore(Long storeId, String storeName, int distanceM, int minOrderAmount, List<String> matchedMenus) {
}