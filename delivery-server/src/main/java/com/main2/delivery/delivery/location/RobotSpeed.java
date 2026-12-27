package com.main2.delivery.delivery.location;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.delivery.weather.WeatherSettings;

// 로봇 속도 (#109). 이동 시뮬레이터(한 걸음)와 위치 처리(남은 시간)가 같이 씀
// 날씨 배수도 여기서 곱함 (#127) → 이동·남은 시간·거점 복귀가 한 번에 같은 속도를 씀
// 로봇은 보도 로봇 한 종류 (차도 로봇은 #129에서 없앰)
// 배속은 관리자 시연 배속 카드 값(Redis, SimulationSpeed)을 그때그때 읽음 → 카드를 바꾸면 이동·복귀·충전이 바로 따라감 (DUDU-138)
// 로봇만 카드보다 빠르게: ×1→10, ×5→20, ×10→40, ×20→60 (녹화·시연용. 조리 시간은 카드 값 그대로)
@Component
public class RobotSpeed {

    // 카드 배속 → 로봇 배속. 표에 없는 값(API 로 직접 넣은 값)은 카드 값 그대로
    private static final Map<Double, Double> ROBOT_SCALE = Map.of(1.0, 10.0, 5.0, 20.0, 10.0, 40.0, 20.0, 60.0);

    private final double metersPerSecond;
    private final SimulationSpeed simulationSpeed;
    private final WeatherSettings weatherSettings;

    public RobotSpeed(@Value("${ddip.delivery.speed-mps}") double metersPerSecond,
            SimulationSpeed simulationSpeed,
            WeatherSettings weatherSettings) {
        this.metersPerSecond = metersPerSecond;
        this.simulationSpeed = simulationSpeed;
        this.weatherSettings = weatherSettings;
    }

    // 실제 속도 (m/s). 이동 시뮬레이터가 실제 시간 기준으로 계산할 때 (#121)
    // 지금 날씨의 속도 배수를 곱함 (비 0.8, 눈 0.6 등, #127)
    public double realMetersPerSecond() {
        return metersPerSecond * weatherSettings.current().speedFactor();
    }

    // 시연 속도 (m/s) = 실제 속도 x 배속. 남은 시간 계산용
    public double demoMetersPerSecond() {
        return realMetersPerSecond() * timeScale();
    }

    // 시연 배속. 실제 1초 = 시연 timeScale초
    public double timeScale() {
        double card = simulationSpeed.speed();
        return ROBOT_SCALE.getOrDefault(card, card);
    }
}
