package com.main2.delivery.core.entity;

// 로봇 종류 (#109). 종류에 따라 다니는 길(경로 API)과 속도가 다름
public enum RobotType {
    SIDEWALK, // 보도 로봇: 법상 보행자, 인도·횡단보도로 (보행자 경로)
    ROAD // 차도 로봇: 도로로 (자동차 경로). 시연용 확장
}