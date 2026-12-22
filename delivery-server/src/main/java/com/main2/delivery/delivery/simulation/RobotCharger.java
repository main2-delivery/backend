package com.main2.delivery.delivery.simulation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.delivery.location.RobotSpeed;
import com.main2.delivery.delivery.repository.RobotRepository;

import lombok.extern.slf4j.Slf4j;

// 충전 시뮬레이션: 대기 중인 로봇은 그 자리에서 조금씩 충전
// 배터리가 모자란 로봇은 배차 명령에서 LOW_BATTERY로 거절되고, 충전되면 다시 후보가 됨
// 충전 속도는 "실제 1분당 %". 시연 배속만큼 빨라짐 (배속 20이면 2%/분 → 화면에선 40%/분)
// 실제 로봇이 붙으면 이동 시뮬레이터와 같이 끔 (배터리는 로봇이 보내 주는 값을 씀)
@Slf4j
@Component
@ConditionalOnProperty(name = "ddip.delivery.simulation-enabled", havingValue = "true", matchIfMissing = true)
public class RobotCharger {

    private final RobotRepository robotRepository;
    private final int percentPerTick; // 한 주기에 오르는 배터리 %

    public RobotCharger(RobotRepository robotRepository,
            RobotSpeed robotSpeed,
            @Value("${ddip.delivery.battery.charge-percent-per-minute}") double percentPerMinute,
            @Value("${ddip.delivery.battery.charge-interval-ms}") long intervalMs) {
        this.robotRepository = robotRepository;
        double perTick = percentPerMinute * (intervalMs / 60000.0) * robotSpeed.timeScale();
        this.percentPerTick = (int) Math.max(1, Math.round(perTick)); // 배터리가 정수라 최소 1%
    }

    @Scheduled(fixedDelayString = "${ddip.delivery.battery.charge-interval-ms}")
    @Transactional
    public void charge() {
        int charged = robotRepository.charge(RobotStatus.IDLE, percentPerTick);
        if (charged > 0) {
            log.debug("대기 로봇 {}대 충전 +{}%", charged, percentPerTick);
        }
    }
}
