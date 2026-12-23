package com.main2.delivery.core.entity;

// 로봇 상태 (#101)
public enum RobotStatus {
    IDLE,         // 대기 (배차 가능)
    DELIVERING,   // 배정 ~ 배달 완료까지 (다른 주문에 못 붙음)
    MAINTENANCE,  // 정비 중: 배차 명령을 고장으로 거절한 로봇. 수리 완료 전까지 후보에서 빠짐 (#111)
    RETURNING,    // 거점 복귀 중: 배터리가 기준 밑이라 소속 거점으로 가는 중. 배차 후보 아님 (#128)
    CHARGING      // 거점 충전 중: 다 차면 IDLE (#128)
}
