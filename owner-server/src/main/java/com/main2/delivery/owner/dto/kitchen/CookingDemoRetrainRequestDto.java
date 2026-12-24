package com.main2.delivery.owner.dto.kitchen;

// 관리자 [시연 데이터로 재학습] { "shift": 6 } — 가짜 가게가 AI 예측보다 몇 분 느린지(-10 ~ 15, 0 이면 대조군)
public record CookingDemoRetrainRequestDto(Double shift) {
}
