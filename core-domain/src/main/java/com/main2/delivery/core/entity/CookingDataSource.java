package com.main2.delivery.core.entity;

// 재학습 데이터 구분 (DUDU-116, V30). 접수 순간 배속 1 = REAL, 배속 > 1 = DEMO(시연)
public enum CookingDataSource {
    REAL, DEMO;

    // ml-python 계약 값 ("real" / "demo")
    public String code() {
        return name().toLowerCase();
    }
}
