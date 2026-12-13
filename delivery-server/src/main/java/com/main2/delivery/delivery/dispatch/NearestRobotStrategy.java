package com.main2.delivery.delivery.dispatch;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 기본 배차: 가게(픽업 위치)에서 직선거리가 가장 가까운 대기 로봇
@Component 
public class NearestRobotStrategy implements DispatchStrategy{

    @Override 
    public Optional<RobotEntity> choose(DeliveryEntity delivery, List<RobotEntity> idleRobots) {
        RobotEntity nearest = null;
        double nearestMeters = Double.MAX_VALUE;

        for (RobotEntity robot : idleRobots){
            double meters = GeoMath.meters(robot.getLat(), robot.getLng(), 
                    delivery.getPickupLat(), delivery.getPickupLng());
            if(meters < nearestMeters) {
                nearest = robot;
                nearestMeters = meters;
            }
        }
        return Optional.ofNullable(nearest);
    }
}
