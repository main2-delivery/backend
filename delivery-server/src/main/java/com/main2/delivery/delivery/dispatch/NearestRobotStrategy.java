package com.main2.delivery.delivery.dispatch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 기본 배차(그리디): 오래 기다린 배달부터, 가게(픽업 위치)에서 직선거리가 가장 가까운 로봇
// 앞 배달이 로봇을 먼저 가져가서 전체 거리 합은 최적이 아닐 수 있음 → 헝가리안(#39)과 비교할 기준선
@Component
public class NearestRobotStrategy implements DispatchStrategy {

    @Override
    public List<DispatchPair> match(List<DeliveryEntity> deliveries, List<RobotEntity> robots,
            DispatchExclusions exclusions) {
        List<DispatchPair> pairs = new ArrayList<>();
        Set<Long> usedRobotIds = new HashSet<>(); // 이번 회차에 이미 짝 지어진 로봇

        for (DeliveryEntity delivery : deliveries) {
            RobotEntity nearest = null;
            double nearestMeters = Double.MAX_VALUE;

            for (RobotEntity robot : robots) {
                if (usedRobotIds.contains(robot.getId())) {
                    continue;
                }
                if (exclusions.isExcluded(delivery.getId(), robot.getId())) {
                    continue;
                }
                double meters = GeoMath.meters(robot.getLat(), robot.getLng(),
                        delivery.getPickupLat(), delivery.getPickupLng());
                if (meters < nearestMeters) {
                    nearest = robot;
                    nearestMeters = meters;
                }
            }

            if (nearest != null) {
                usedRobotIds.add(nearest.getId());
                pairs.add(new DispatchPair(delivery, nearest, (int) Math.round(nearestMeters)));
            }
        }
        return pairs;
    }
}