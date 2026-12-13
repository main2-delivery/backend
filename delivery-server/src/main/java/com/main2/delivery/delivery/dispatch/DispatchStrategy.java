package com.main2.delivery.delivery.dispatch;

import java.util.List;
import java.util.Optional;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 배차 전략: 배달 하나에 어떤 대기 로봇을 보낼지 고른다
// 지금은 NearestRobotStrategy(가장 가까운 로봇). Sprint 3에 헝가리안(#39)·비용식(#60)을 구현체만 바꿔 Before/After 비교
public interface  DispatchStrategy {

    // 보낼 로봇이 없으면 빈 Optional (배달은 대기열에 그대로 남음)
    Optional<RobotEntity> choose(DeliveryEntity delivery, List<RobotEntity> idleRobots);
}
