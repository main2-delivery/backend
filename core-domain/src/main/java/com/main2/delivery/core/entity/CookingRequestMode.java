package com.main2.delivery.core.entity;

// 조리 시간 예측을 부른 때의 주방 모드 (DUDU-68)
public enum CookingRequestMode {
    NORMAL,   // 기본: 점주 입력 옆에 추천값만 보여 줌
    AUTO,     // 자동 접수 모드: 조리 중 10건 미만·P50 60분 이하면 자동 접수, 그 외 점주가 선택
    BUSY;     // 바쁨 모드: 조리 중 10건 미만·P50 60분 이하면 자동 접수, 그 외(주문 폭주) 자동 거절

    public static CookingRequestMode of(KitchenMode mode) {
        return switch (mode) {
            case MANUAL -> NORMAL;
            case AUTO -> AUTO;
            case BUSY -> BUSY;
        };
    }
}
