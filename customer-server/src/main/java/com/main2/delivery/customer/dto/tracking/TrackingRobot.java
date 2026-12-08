package com.main2.delivery.customer.dto.tracking;

import java.math.BigDecimal;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.customer.util.DistanceUtils;

import lombok.Getter;

// 추적 화면의 로봇 정보 (배정된 뒤에만 있음)
@Getter
public class TrackingRobot {
    private final Long robotId;
    private final String name;
    private final BigDecimal lat;
    private final BigDecimal lng;
    private final String phase;              // TO_STORE / TO_CUSTOMER / ARRIVED
    private final Integer remainingMeters;   // 지금 가는 곳까지 직선거리

    private TrackingRobot(RobotEntity robot, String phase, Integer remainingMeters) {
        this.robotId = robot.getId();
        this.name = robot.getName();
        this.lat = robot.getLat();
        this.lng = robot.getLng();
        this.phase = phase;
        this.remainingMeters = remainingMeters;
    }

    // 배달에서 만들기. 배정 전(로봇 없음)이면 null
    public static TrackingRobot from(DeliveryEntity delivery) {
        RobotEntity robot = delivery.getRobot();
        if (robot == null) {
            return null;
        }
        DeliveryStatus status = delivery.getStatus();
        if (status == DeliveryStatus.ASSIGNED) {
            // 배정됨: 로봇이 가게로 가는 중
            return new TrackingRobot(robot, "TO_STORE",
                    meters(robot, delivery.getPickupLat(), delivery.getPickupLng()));
        }
        if (status == DeliveryStatus.DELIVERING) {
            // 출발: 음식 싣고 집으로 가는 중
            return new TrackingRobot(robot, "TO_CUSTOMER",
                    meters(robot, delivery.getDropoffLat(), delivery.getDropoffLng()));
        }
        // 배달 완료
        return new TrackingRobot(robot, "ARRIVED", 0);
    }

    private static Integer meters(RobotEntity robot, BigDecimal lat, BigDecimal lng) {
        return (int) Math.round(DistanceUtils.meters(robot.getLat(), robot.getLng(), lat, lng));
    }
}