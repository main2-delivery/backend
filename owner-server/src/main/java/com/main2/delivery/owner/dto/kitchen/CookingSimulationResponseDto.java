package com.main2.delivery.owner.dto.kitchen;

import java.util.List;

// 관리자 조리 시간 시뮬레이터 (DUDU-116): 조리 중 주문이 0~20건일 때 같은 주문의 예측·판정
// source: MODEL(ml-python) / STATS(ml-python 실패 → 가게 통계), autoLimit·concurrentLimit: 바쁨 모드 자동 거절 기준선
public record CookingSimulationResponseDto(Long storeId, String storeName, String mode, int menuCount,
        String modelVersion, long elapsedMillis, int autoLimit, int concurrentLimit, List<Point> points) {

    public record Point(int cookingOrderCount, double p50, double p75, int displayMinutes, String decision, String source) {
    }

    public record StoreOption(Long storeId, String storeName, String category) {
    }
}
