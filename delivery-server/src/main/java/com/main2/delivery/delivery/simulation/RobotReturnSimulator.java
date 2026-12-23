package com.main2.delivery.delivery.simulation;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.HubEntity;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.delivery.location.RobotLocationService;
import com.main2.delivery.delivery.location.RobotSpeed;
import com.main2.delivery.delivery.repository.HubRepository;
import com.main2.delivery.delivery.repository.RobotRepository;
import com.main2.delivery.delivery.route.Route;
import com.main2.delivery.delivery.route.RouteService;

import lombok.extern.slf4j.Slf4j;

// 거점 복귀 이동 (#128): RETURNING 로봇을 주기마다 소속 거점 쪽으로 한 걸음씩
// 배달 이동(RobotMovementSimulator)과 같은 방식: 경로는 복귀 시작 때 한 번 받고, 실제 시간 × 배속만큼 이동
// 도착 판정·충전 시작은 RobotLocationService.updateReturning
@Slf4j
@Component
@ConditionalOnProperty(name = "ddip.delivery.simulation-enabled", havingValue = "true", matchIfMissing = true)
public class RobotReturnSimulator {

    private final RobotRepository robotRepository;
    private final HubRepository hubRepository;
    private final RobotLocationService robotLocationService;
    private final RouteService routeService;
    private final RobotSpeed robotSpeed;
    private final double intervalSeconds; // 한 주기 시간(초)

    public RobotReturnSimulator(RobotRepository robotRepository,
            HubRepository hubRepository,
            RobotLocationService robotLocationService,
            RouteService routeService,
            RobotSpeed robotSpeed,
            @Value("${ddip.delivery.move-interval-ms}") long moveIntervalMs) {
        this.robotRepository = robotRepository;
        this.hubRepository = hubRepository;
        this.robotLocationService = robotLocationService;
        this.routeService = routeService;
        this.robotSpeed = robotSpeed;
        this.intervalSeconds = moveIntervalMs / 1000.0;
    }

    @Scheduled(fixedDelayString = "${ddip.delivery.move-interval-ms}")
    public void move() {
        for (RobotEntity robot : robotRepository.findByStatus(RobotStatus.RETURNING)) {
            LatLng from = robotLocationService.current(robot);
            Route route = routeService.findReturn(robot.getId());
            if (route == null) {
                Optional<LatLng> hub = hubOf(robot);
                if (hub.isEmpty()) {
                    log.warn("소속 거점이 없어 복귀 못 함 robotId={} homeHubId={}", robot.getId(), robot.getHomeHubId());
                    continue;
                }
                route = routeService.returnRouteOf(robot, from, hub.get());   // 복귀 시작 때만 경로 API 호출
            }
            double realSeconds = intervalSeconds * robotSpeed.timeScale();
            double realMps = robotSpeed.realMetersPerSecond(robot.getType());   // 날씨 배수 포함
            LatLng next = route.advance(from, realSeconds, realMps);
            robotLocationService.updateReturning(robot, next, route);
        }
    }

    // 로봇의 소속 거점 좌표
    private Optional<LatLng> hubOf(RobotEntity robot) {
        if (!robot.hasHomeHub()) {
            return Optional.empty();
        }
        Optional<HubEntity> hub = hubRepository.findById(robot.getHomeHubId());
        return hub.map(h -> new LatLng(h.getLat().doubleValue(), h.getLng().doubleValue()));
    }
}
