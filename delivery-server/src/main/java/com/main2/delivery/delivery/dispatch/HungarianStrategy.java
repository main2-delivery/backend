package com.main2.delivery.delivery.dispatch;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 헝가리안 배차 (#39): 배달 여러 건 × 로봇 여러 대를 한꺼번에 보고 총거리가 최소인 조합
// 비용 = 로봇 → 가게(픽업) 직선거리. NearestRobotStrategy와 같은 비용이라 "배정 방식"만 다른 공정한 비교
//
// 기아 방지: 로봇보다 배달이 많으면 오래 기다린 배달부터 로봇 수만큼만 후보로
//   (전부 넣으면 총거리만 보고 먼 곳의 오래된 배달을 계속 뒤로 미룰 수 있음)
//   남은 배달은 다음 회차·주기에 (스케줄러가 다시 부름)
@Component
public class HungarianStrategy implements DispatchStrategy {

    // 제외된 짝 비용. 알고리즘은 어떻게든 짝을 만들기 때문에, 이 비용으로 붙은 짝은 결과에서 버림
    // 무한대를 쓰면 빼기 계산에서 NaN이 나서 아주 큰 유한값을 씀
    private static final double EXCLUDED = 1_000_000_000;

    @Override
    public List<DispatchPair> match(List<DeliveryEntity> deliveries, List<RobotEntity> robots,
            DispatchExclusions exclusions) {
        List<DispatchPair> pairs = new ArrayList<>();
        if (deliveries.isEmpty() || robots.isEmpty()) {
            return pairs;
        }

        // deliveries는 오래 기다린 순으로 들어옴 → 앞에서부터 로봇 수만큼
        int n = Math.min(deliveries.size(), robots.size());
        List<DeliveryEntity> targets = deliveries.subList(0, n);

        // 비용 행렬: 행 = 배달, 열 = 로봇
        double[][] cost = new double[n][robots.size()];
        for (int i = 0; i < n; i++) {
            DeliveryEntity delivery = targets.get(i);
            for (int j = 0; j < robots.size(); j++) {
                RobotEntity robot = robots.get(j);
                if (exclusions.isExcluded(delivery.getId(), robot.getId())) {
                    cost[i][j] = EXCLUDED;
                } else {
                    cost[i][j] = GeoMath.meters(robot.getLat(), robot.getLng(),
                            delivery.getPickupLat(), delivery.getPickupLng());
                }
            }
        }

        int[] assigned = HungarianAlgorithm.solve(cost);

        for (int i = 0; i < n; i++) {
            int j = assigned[i];
            if (j < 0 || cost[i][j] >= EXCLUDED) {
                continue;   // 줄 수 있는 로봇이 제외된 짝뿐 → 이번엔 빠짐
            }
            pairs.add(new DispatchPair(targets.get(i), robots.get(j), (int) Math.round(cost[i][j])));
        }
        return pairs;
    }
}
