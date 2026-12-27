package com.main2.delivery.delivery.simulation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.delivery.location.RobotSpeed;
import com.main2.delivery.delivery.repository.RobotRepository;
import com.main2.delivery.delivery.robot.RobotBattery;

import lombok.extern.slf4j.Slf4j;

// 충전 시뮬레이션 (#126, #128). 주기마다 순서대로
//   1) 거점 충전: CHARGING 로봇 배터리 +n%
//   2) 다 찬 로봇: CHARGING → IDLE (배차 후보로 돌아옴)
//   3) 배터리가 기준 밑인 대기 로봇: IDLE → RETURNING (거점 복귀는 RobotReturnSimulator가 움직임)
//   4) 소속 거점이 없는 대기 로봇: 제자리 충전 (V31 이전처럼)
// 충전 속도는 "실제 1분당 %". 시연 배속만큼 빨라짐 (배속 20이면 2%/분 → 화면에선 40%/분)
// 실제 로봇이 붙으면 이동 시뮬레이터와 같이 끔 (배터리는 로봇이 보내 주는 값을 씀)
@Slf4j
@Component
@ConditionalOnProperty(name = "ddip.delivery.simulation-enabled", havingValue = "true", matchIfMissing = true)
public class RobotCharger {

    private final RobotRepository robotRepository;
    private final RobotBattery robotBattery;
    private final RobotSpeed robotSpeed;
    private final double percentPerRealTick; // 배속 1일 때 한 주기에 오르는 배터리 %

    public RobotCharger(RobotRepository robotRepository,
            RobotSpeed robotSpeed,
            RobotBattery robotBattery,
            @Value("${ddip.delivery.battery.charge-percent-per-minute}") double percentPerMinute,
            @Value("${ddip.delivery.battery.charge-interval-ms}") long intervalMs) {
        this.robotRepository = robotRepository;
        this.robotBattery = robotBattery;
        this.robotSpeed = robotSpeed;
        this.percentPerRealTick = percentPerMinute * (intervalMs / 60000.0);
    }

    @Scheduled(fixedDelayString = "${ddip.delivery.battery.charge-interval-ms}")
    @Transactional
    public void charge() {
        // 배속은 주기마다 다시 읽음 (시연 배속을 실행 중에 바꾸게 되어도 따라가게)
        int percentPerTick = (int) Math.max(1, Math.round(percentPerRealTick * robotSpeed.timeScale())); // 정수라 최소 1%
        int charging = robotRepository.chargeAtHub(RobotStatus.CHARGING, percentPerTick);
        int full = robotRepository.finishCharging(RobotStatus.CHARGING, RobotStatus.IDLE);
        // 항상 복귀(DUDU-137)면 배터리 100 미만인 대기 로봇 전부, 아니면 복귀 기준 밑만
        int returning = robotRepository.sendLowBatteryToHub(RobotStatus.IDLE, RobotStatus.RETURNING,
                robotBattery.idleReturnThreshold());
        int inPlace = robotRepository.chargeInPlace(RobotStatus.IDLE, percentPerTick);
        if (full > 0 || returning > 0) {
            log.info("충전 완료 {}대 → 대기, 배터리 부족 {}대 → 거점 복귀", full, returning);
        }
        if (charging > 0 || inPlace > 0) {
            log.debug("충전 +{}% : 거점 {}대, 제자리 {}대", percentPerTick, charging, inPlace);
        }
    }
}
