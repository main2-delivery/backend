package com.main2.delivery.delivery.dispatch;

import java.util.List;

import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 설정된 배차 방식으로 짝을 만든다 (#39)
// 전략 빈이 여러 개라 스케줄러는 이 라우터만 부름 (DispatchStrategy 타입으로 받으면 후보가 여러 개라 주입 실패)
// 새 방식이 예외를 던지면 기본 방식(가까운 로봇)으로 대신 → 배차가 멈추지 않게. 실제로 쓴 방식을 같이 돌려줌
// 이 클래스는 DispatchStrategy를 구현하지 않음 (구현하면 또 같은 타입 후보가 늘어남)
@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchStrategyRouter {

    private final NearestRobotStrategy nearestRobotStrategy;
    private final HungarianStrategy hungarianStrategy;
    private final DispatchSettings dispatchSettings;

    public DispatchPlan match(List<DeliveryEntity> deliveries, List<RobotEntity> robots,
            DispatchExclusions exclusions) {
        DispatchMethod method = dispatchSettings.getMethod();
        if (method == DispatchMethod.NEAREST) {
            return new DispatchPlan(nearestRobotStrategy.match(deliveries, robots, exclusions), DispatchMethod.NEAREST);
        }
        try {
            return new DispatchPlan(strategyOf(method).match(deliveries, robots, exclusions), method);
        } catch (RuntimeException e) {
            log.warn("배차 방식 {} 실패, 가까운 로봇 방식으로 대신 : {}", method, e.getMessage());
            return new DispatchPlan(nearestRobotStrategy.match(deliveries, robots, exclusions), DispatchMethod.NEAREST);
        }
    }

    private DispatchStrategy strategyOf(DispatchMethod method) {
        return switch (method) {
            case HUNGARIAN -> hungarianStrategy;
            case NEAREST -> nearestRobotStrategy;
        };
    }
}
