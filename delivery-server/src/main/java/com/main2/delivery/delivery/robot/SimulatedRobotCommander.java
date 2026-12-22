package com.main2.delivery.delivery.robot;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RejectReason;
import com.main2.delivery.core.entity.RobotEntity;

// 실제 로봇 대신 응답하는 시뮬레이터 (#111)
// - 관제에서 고장 표시한 로봇 → FAULT 거절 (DB 상태는 IDLE이라 겉보기엔 멀쩡, 명령을 보내 봐야 드러남)
// - 이 배달(로봇→가게→고객 집)을 다녀올 배터리가 없으면 → LOW_BATTERY 거절
// - 나머지 → 수락
@Component
public class SimulatedRobotCommander implements RobotCommander {

    private final RobotBattery robotBattery;

    // 고장 표시된 로봇 id. 관제 API 스레드가 쓰고 배차 스케줄러 스레드가 읽어서 동시성 Set
    private final Set<Long> faultyRobotIds = ConcurrentHashMap.newKeySet();

    public SimulatedRobotCommander(RobotBattery robotBattery) {
        this.robotBattery = robotBattery;
    }

    @Override
    public CommandResult dispatch(RobotEntity robot, DeliveryEntity delivery) {
        if (faultyRobotIds.contains(robot.getId())) {
            return CommandResult.reject(RejectReason.FAULT);
        }
        // 필요한 배터리 = (로봇→가게 + 가게→고객 집) km × km당 % + 여유 % (RobotBattery)
        double meters = GeoMath.meters(robot.getLat(), robot.getLng(), delivery.getPickupLat(), delivery.getPickupLng())
                + GeoMath.meters(delivery.getPickupLat(), delivery.getPickupLng(), delivery.getDropoffLat(),
                        delivery.getDropoffLng());
        if (!robotBattery.enough(robot, meters)) {
            return CommandResult.reject(RejectReason.LOW_BATTERY);
        }
        return CommandResult.accept();
    }

    // 관제: 고장 표시 (시연용)
    public void markFault(Long robotId) {
        faultyRobotIds.add(robotId);
    }

    // 관제: 수리 완료
    public void clearFault(Long robotId) {
        faultyRobotIds.remove(robotId);
    }

    public boolean isFaulty(Long robotId) {
        return faultyRobotIds.contains(robotId);
    }
}