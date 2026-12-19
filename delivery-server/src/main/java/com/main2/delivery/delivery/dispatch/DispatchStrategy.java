package com.main2.delivery.delivery.dispatch;

import java.util.List;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 배차 전략: 대기 배달 여러 건과 대기 로봇 여러 대를 받아 짝 목록을 만든다 (#111에서 묶음 방식으로 바꿈)
// 묶음으로 받는 이유: 헝가리안(#39)은 배달 하나씩이 아니라 전체를 한 번에 보고 총거리가 최소인 조합을 고르기 때문
// 지금은 NearestRobotStrategy(앞에서부터 가장 가까운 로봇). #39에서 구현체만 바꿔 Before/After 비교
// 규칙: 한 로봇은 한 짝에만, 제외 목록에 있는 짝은 만들지 않음. 줄 로봇이 없는 배달은 목록에서 빠짐
public interface DispatchStrategy {

    List<DispatchPair> match(List<DeliveryEntity> deliveries, List<RobotEntity> robots, DispatchExclusions exclusions);
}