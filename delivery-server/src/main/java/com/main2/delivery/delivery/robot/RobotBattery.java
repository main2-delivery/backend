package com.main2.delivery.delivery.robot;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.delivery.weather.WeatherSettings;

// 로봇 배터리 규칙을 한 곳에 모음
// - 배차 명령 때: 이 배달을 다녀오고도 여유가 남는지 (SimulatedRobotCommander)
// - 배달 완료 때: 실제로 움직인 거리만큼 차감 (DeliveryService)
// 두 곳이 같은 "km당 %"를 써야 거절 판단과 실제 소모가 어긋나지 않음
// 날씨 배수(비 1.2, 눈 1.4 등)를 곱함 (#127)
@Component
public class RobotBattery {

    private final double percentPerKm;   // 1km 가는 데 드는 배터리 %
    private final int reservePercent;    // 배달을 마치고도 남겨 둘 최소 배터리 %
    private final WeatherSettings weatherSettings;

    public RobotBattery(@Value("${ddip.delivery.battery.percent-per-km}") double percentPerKm,
            @Value("${ddip.delivery.battery.reserve-percent}") int reservePercent,
            WeatherSettings weatherSettings) {
        this.percentPerKm = percentPerKm;
        this.reservePercent = reservePercent;
        this.weatherSettings = weatherSettings;
    }

    // 이 거리를 가는 데 드는 배터리 (%). 조금이라도 움직였으면 최소 1% (올림)
    public int usage(double meters) {
        if (meters <= 0) {
            return 0;
        }
        return (int) Math.ceil(percentFor(meters));
    }

    // 이 거리를 다녀오고도 여유 배터리가 남는지
    public boolean enough(RobotEntity robot, double meters) {
        double needed = percentFor(meters) + reservePercent;
        return robot.getBattery() >= needed;
    }

    // 거리 → 배터리 % (지금 날씨 배수 포함)
    private double percentFor(double meters) {
        return meters / 1000.0 * percentPerKm * weatherSettings.current().batteryFactor();
    }
}
