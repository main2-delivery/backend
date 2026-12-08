package com.main2.delivery.customer.dto.tracking;

import java.math.BigDecimal;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.event.RobotLocation;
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

    private TrackingRobot(RobotEntity robot, BigDecimal lat, BigDecimal lng, String phase, Integer remainingMeters) {
        this.robotId = robot.getId();
        this.name = robot.getName();
        this.lat = lat;
        this.lng = lng;
        this.phase = phase;
        this.remainingMeters = remainingMeters;
    }

    // 배달에서 만들기. 배정 전(로봇 없음)이면 null
    // live: Redis로 받은 실시간 위치 (#37). 없으면 DB에 저장된 로봇 위치 사용
    public static TrackingRobot from(DeliveryEntity delivery, RobotLocation live) {
        RobotEntity robot = delivery.getRobot();
        if (robot == null) {
            return null;
        }
        DeliveryStatus status = delivery.getStatus();
        if (status == DeliveryStatus.DELIVERED) {
            // 배달 완료: 도착하면서 DB에 위치 저장됨
            return new TrackingRobot(robot, robot.getLat(), robot.getLng(), "ARRIVED", 0);
        }

        // 이동 중: 실시간 위치가 있으면 그걸, 없으면 DB 위치
        BigDecimal lat = live == null ? robot.getLat() : BigDecimal.valueOf(live.lat());
        BigDecimal lng = live == null ? robot.getLng() : BigDecimal.valueOf(live.lng());

        if (status == DeliveryStatus.ASSIGNED) {
            // 배정됨: 로봇이 가게로 가는 중
            return new TrackingRobot(robot, lat, lng, "TO_STORE",
                    meters(lat, lng, delivery.getPickupLat(), delivery.getPickupLng()));
        }
        // 출발: 음식 싣고 집으로 가는 중
        return new TrackingRobot(robot, lat, lng, "TO_CUSTOMER",
                meters(lat, lng, delivery.getDropoffLat(), delivery.getDropoffLng()));
    }

    private static Integer meters(BigDecimal fromLat, BigDecimal fromLng, BigDecimal toLat, BigDecimal toLng) {
        return (int) Math.round(DistanceUtils.meters(fromLat, fromLng, toLat, toLng));
    }
}