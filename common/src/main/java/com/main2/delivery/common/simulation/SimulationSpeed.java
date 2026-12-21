package com.main2.delivery.common.simulation;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 시연 배속 (DUDU-58, 방식 B): 시각은 실제 그대로 두고 "시뮬레이션 안에서 걸리는 시간 길이"만 배속으로 나눈다
// 예) 배속 20: 조리 15분 → 실제 45초 기다림 / 화면에는 "14분 30초"처럼 가상 시간으로 보여 줌
// DB 시각·토큰·결제·스케줄러·매출 집계는 배속과 무관 (실제 시각)
// 값은 서버 모두가 Redis 한 곳(REDIS_KEY)을 봄 → SimulationSpeedSync 가 바뀌면 바로 갱신
@Component
public class SimulationSpeed {

    public static final String REDIS_KEY = "ddip:sim:speed";               // 지금 배속 (없으면 yml 시작값)
    public static final String CHANNEL = "ddip:sim:speed-changed";         // 바뀌었다는 알림 (Pub/Sub)
    public static final double MIN = 1;
    public static final double MAX = 60;   // 그 이상이면 위치 갱신 1초에 로봇이 수백 m씩 점프해 지도가 끊겨 보임

    private final double initial;
    private volatile double speed;          // 스케줄러·요청 스레드가 같이 읽음

    public SimulationSpeed(@Value("${ddip.simulation.speed:1}") double initial) {
        this.initial = clamp(initial);
        this.speed = this.initial;
    }

    public double speed() {
        return speed;
    }

    // yml 시작값 (Redis 에 값이 없을 때 돌아갈 값)
    public double initial() {
        return initial;
    }

    public void apply(double next) {
        this.speed = clamp(next);
    }

    public static boolean isValid(double value) {
        return value >= MIN && value <= MAX;
    }

    // 가상 길이 → 실제로 기다릴 길이 (15분 ÷ 20 = 45초)
    public Duration toReal(Duration virtual) {
        return Duration.ofMillis(Math.round(virtual.toMillis() / speed));
    }

    // 실제 길이 → 화면에 보여 줄 가상 길이 (45초 × 20 = 15분)
    public Duration toVirtual(Duration real) {
        return Duration.ofMillis(Math.round(real.toMillis() * speed));
    }

    private static double clamp(double value) {
        if (Double.isNaN(value)) {
            return MIN;
        }
        return Math.max(MIN, Math.min(MAX, value));
    }
}
