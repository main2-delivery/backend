package com.main2.delivery.delivery.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.delivery.dto.RobotResponse;
import com.main2.delivery.delivery.exception.DeliveryErrorCode;
import com.main2.delivery.delivery.repository.RobotRepository;
import com.main2.delivery.delivery.robot.RobotBattery;
import com.main2.delivery.delivery.robot.SimulatedRobotCommander;

import lombok.RequiredArgsConstructor;

// 로봇 고장·정비·수리 (#111)
//   관제 "고장 표시" → 시뮬레이터에만 표시 (DB는 IDLE 그대로)
//   배차 명령을 FAULT로 거절 → breakDown: MAINTENANCE (배차 후보에서 빠짐)
//   관제 "수리 완료" → 고장 표시 해제 + MAINTENANCE면 IDLE
// 거점 도착 (#128): RETURNING → CHARGING + 복귀하며 쓴 배터리 차감
@Service
@RequiredArgsConstructor
public class RobotService {

    private final RobotRepository robotRepository;
    private final SimulatedRobotCommander simulatedRobotCommander;
    private final RobotBattery robotBattery;

    // 관제: 고장 표시 (시연용). 배달 중인 로봇이면 지금 배달은 마치고, 다음 배차 명령 때 거절함
    @Transactional(readOnly = true)
    public RobotResponse markFault(Long robotId) {
        RobotEntity robot = findRobot(robotId);
        simulatedRobotCommander.markFault(robotId);
        return RobotResponse.from(robot);
    }

    // 배차 명령을 고장으로 거절한 로봇 → 정비 상태
    @Transactional
    public void breakDown(Long robotId) {
        RobotEntity robot = findRobot(robotId);
        robot.breakDown();
    }

    // 관제: 수리 완료
    @Transactional
    public RobotResponse repair(Long robotId) {
        RobotEntity robot = findRobot(robotId);
        simulatedRobotCommander.clearFault(robotId);
        if (robot.getStatus() == RobotStatus.MAINTENANCE) {
            robot.repair();
        }
        return RobotResponse.from(robot);
    }

    // 거점 도착: 복귀 중 → 충전 중, 위치는 거점 좌표로, 복귀 이동 거리만큼 배터리 차감 (#128)
    // 그사이 관제 등으로 상태가 바뀌었으면(복귀 중이 아니면) 아무것도 안 함
    @Transactional
    public void arriveHub(Long robotId, LatLng hub, double travelledMeters) {
        RobotEntity robot = findRobot(robotId);
        if (robot.getStatus() != RobotStatus.RETURNING) {
            return;
        }
        robot.arriveHub(BigDecimal.valueOf(hub.lat()), BigDecimal.valueOf(hub.lng()));
        robot.useBattery(robotBattery.usage(travelledMeters));
    }

    private RobotEntity findRobot(Long robotId) {
        return robotRepository.findById(robotId)
                .orElseThrow(() -> new BusinessException(DeliveryErrorCode.ROBOT_NOT_FOUND));
    }
}