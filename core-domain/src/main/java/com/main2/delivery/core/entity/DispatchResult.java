package com.main2.delivery.core.entity;

// 배차 명령 결과 (#111)
public enum DispatchResult {
    ACCEPTED, // 로봇이 수락 → 배정 확정
    REJECTED // 로봇이 거절 → 다음 회차에 다른 로봇
}