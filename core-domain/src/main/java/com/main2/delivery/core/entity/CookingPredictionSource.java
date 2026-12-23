package com.main2.delivery.core.entity;

// 예측값을 어디서 얻었나 (DUDU-68)
public enum CookingPredictionSource {
    MODEL,   // ml-python LightGBM
    STATS,   // 모델 실패 때 가게 통계로 대신
    NONE     // 예측 없음 (점주가 직접 접수한 기록만)
}
