package com.main2.delivery.delivery.route;

// 길 종류 (속도 시뮬레이션, #121). 실제 배수는 SpeedRules가 설정값으로 정함
public enum PathKind {
    NORMAL,     // 일반 보행로·차도 (기본 속도)
    SHARED,     // 차도·인도가 안 나뉜 길 (사람·차 피해 감)
    SLOW        // 육교·지하보도·계단 (실제 로봇은 못 가서 크게 감속)
}