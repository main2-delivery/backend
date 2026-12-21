package com.main2.delivery.delivery.location;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.RobotType;

// 로봇 종류별 속도 (#109). 이동 시뮬레이터(한 걸음)와 위치 처리(남은 시간)가 같이 씀
@Component
public class RobotSpeed {

    private final double sidewalkMps;
    private final double roadMps;
    private final double timeScale;

    public RobotSpeed(@Value("${ddip.delivery.speed.sidewalk-mps}") double sidewalkMps,
            @Value("${ddip.delivery.speed.road-mps}") double roadMps,
            @Value("${ddip.delivery.time-scale}") double timeScale) {
        this.sidewalkMps = sidewalkMps;
        this.roadMps = roadMps;
        this.timeScale = timeScale;
    }

    // 실제 속도 (m/s). 이동 시뮬레이터가 실제 시간 기준으로 계산할 때 (#121)
    public double realMetersPerSecond(RobotType type) {
        return type == RobotType.ROAD ? roadMps : sidewalkMps;
    }

    // 시연 속도 (m/s) = 실제 속도 x 배속. 남은 시간 계산용
    public double demoMetersPerSecond(RobotType type) {
        return realMetersPerSecond(type) * timeScale;
    }

    // 시연 배속. 실제 1초 = 시연 timeScale초
    public double timeScale() {
        return timeScale;
    }
}