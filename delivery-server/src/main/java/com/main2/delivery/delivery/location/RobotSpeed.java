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

    // 시연 속도 (m/s) = 실제 속도 x 배속
    public double demoMetersPerSecond(RobotType type) {
        double real = type == RobotType.ROAD ? roadMps : sidewalkMps;
        return real * timeScale;
    }
}
