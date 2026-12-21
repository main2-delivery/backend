package com.main2.delivery.common.log;

// 로그 저장 방식 (#69). ddip.log.mode (LOG_MODE)
// 응답 시간 Before/After 비교용으로 셋 다 둠
public enum LogMode {
    OFF,    // 안 남김 (로그 테이블이 없는 서버 기본값)
    SYNC,   // 요청 스레드에서 바로 INSERT
    ASYNC   // 큐에 넣고 전용 스레드가 묶어서 INSERT (고객·업주 서버 기본값)
}