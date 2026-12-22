package com.main2.delivery.core.entity;

// ml-python 이 돌려준 판정 (DUDU-68)
public enum CookingDecision {
    AUTO_ELIGIBLE,   // 바쁨 모드에서 자동 수락 가능
    REVIEW,          // 예측이 길어서 점주 확인 필요
    RESTRICTED,      // 너무 길거나 밀린 주문이 많아 자동 수락 막음
    MANUAL           // 평소 모드: 추천만, 접수는 점주
}
