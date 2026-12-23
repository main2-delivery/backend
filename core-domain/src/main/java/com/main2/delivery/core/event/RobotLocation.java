package com.main2.delivery.core.event;

import java.time.Instant;

// 로봇 위치 (배달 서버 → 고객 서버). 1초마다라 RabbitMQ·DB를 거치지 않고 Redis Pub/Sub로 (ADR-0005)
// 고객 서버가 받아서 추적 화면 SSE "robot-location" 으로 그대로 내보냄
public record RobotLocation(
        Long orderId,            // 거점 복귀 중(TO_HUB)이면 null
        Long robotId,
        String robotName,
        double lat,
        double lng,
        String phase,            // TO_STORE(가게로 가는 중) / TO_CUSTOMER(고객에게 가는 중) / TO_HUB(거점 복귀 중)
        long remainingSeconds,   // 고객 집 도착까지 남은 시간(초). 시연 배속 기준
        double routeRemainingMeters,     // 고객 집까지 남은 거리 - 경로(티맵)를 따라 (도착 예측 비교 P2·P3)
        double straightRemainingMeters,  // 고객 집까지 남은 거리 - 직선 (도착 예측 비교 P1)
        int remainingCrosswalks,         // 고객 집까지 남은 횡단보도 수 (P3). 횡단보도 정보가 없으면 0
        Instant measuredAt       // 위치를 잰 시각. 실제 GPS가 붙으면 순서 뒤바뀜 처리에 씀
) {
    public static final String CHANNEL = "ddip:robot-location";
    // 거점 복귀 위치는 채널을 따로 (#128): 주문이 없어서 고객 서버(추적 화면)는 받을 필요가 없음. 관리자 관제만 구독
    public static final String RETURN_CHANNEL = "ddip:robot-return";
    public static final String TO_STORE = "TO_STORE";
    public static final String TO_CUSTOMER = "TO_CUSTOMER";
    public static final String TO_HUB = "TO_HUB";
}