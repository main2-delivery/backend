package com.main2.delivery.core.event;

import java.time.Instant;

// 로봇 위치 (배달 서버 → 고객 서버). 1초마다라 RabbitMQ·DB를 거치지 않고 Redis Pub/Sub로 (ADR-0005)
// 고객 서버가 받아서 추적 화면 SSE "robot-location" 으로 그대로 내보냄
public record RobotLocation(
        Long orderId,
        Long robotId,
        String robotName,
        double lat,
        double lng,
        String phase,            // TO_STORE(가게로 가는 중) / TO_CUSTOMER(고객에게 가는 중)
        long remainingSeconds,   // 고객 집 도착까지 남은 시간(초). 시연 배속 기준
        Instant measuredAt       // 위치를 잰 시각. 실제 GPS가 붙으면 순서 뒤바뀜 처리에 씀
) {
    public static final String CHANNEL = "ddip:robot-location";
    public static final String TO_STORE = "TO_STORE";
    public static final String TO_CUSTOMER = "TO_CUSTOMER";
}