package com.main2.delivery.delivery.dispatch;

// 배차 방식 (#39). 실행 중에 API로 바꿀 수 있음 (DispatchSettings)
public enum DispatchMethod {
    NEAREST,    // 오래 기다린 배달부터 가장 가까운 로봇 (그리디, 기준선)
    HUNGARIAN   // 배달 여러 건과 로봇 여러 대를 한꺼번에 보고 총거리가 최소인 조합
}
