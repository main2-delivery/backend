package com.main2.delivery.core.entity;

// 재학습 결과 (DUDU-116, V30). ACTIVE = 지금 쓰는 모델(source 별 1개), REJECTED = 검증 탈락, RETIRED = 교체돼 내려감
public enum CookingModelStatus {
    ACTIVE, REJECTED, RETIRED
}
