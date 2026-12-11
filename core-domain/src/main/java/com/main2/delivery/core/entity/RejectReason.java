package com.main2.delivery.core.entity;

// 로봇이 배차 명령을 거절한 이유 (#111)
public enum RejectReason {
    FAULT,        // 고장 → 정비 상태로, 수리 전까지 모든 배달에서 제외
    LOW_BATTERY,  // 이 배달을 다녀올 배터리가 부족 → 이 배달에서만 제외 (가까운 다른 배달은 가능)
    NO_RESPONSE   // 명령에 응답 없음 (실제 로봇 연동 시 시간 초과용, 시뮬레이터는 아직 안 씀)
}