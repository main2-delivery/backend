package com.main2.delivery.customer.service.store;

// 가게 목록 정렬 기준 (DUDU-38)
public enum StoreSort {
    DEFAULT,        // 추천순: 별점·리뷰 수·거리·배달팁 점수
    DISTANCE,       // 가까운 순
    RATING,         // 별점 높은 순 (리뷰 수 보정)
    DELIVERY_FEE;   // 배달팁 낮은 순

    // 비었거나 모르는 값이면 추천순
    public static StoreSort from(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        for (StoreSort sort : values()) {
            if (sort.name().equalsIgnoreCase(value.trim())) {
                return sort;
            }
        }
        return DEFAULT;
    }
}