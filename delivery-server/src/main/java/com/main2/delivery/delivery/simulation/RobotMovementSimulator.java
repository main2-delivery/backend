package com.main2.delivery.delivery.simulation;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.delivery.location.RobotLocationService;
import com.main2.delivery.delivery.location.RobotSpeed;
import com.main2.delivery.delivery.repository.DeliveryRepository;
import com.main2.delivery.delivery.route.Route;
import com.main2.delivery.delivery.route.RouteService;

// 로봇 이동 시뮬레이션: 주기마다 경로를 따라 한 걸음씩 움직여 위치를 RobotLocationService에 넘김
// 할 일은 "다음 위치 계산"뿐. 저장·전송·도착 판정은 RobotLocationService
// 경로는 RouteService (티맵 경로, 못 받으면 직선, #109). 한 걸음 크기는 로봇 종류별 속도
// 실제 로봇(GPS)이 붙으면 simulation-enabled=false 로 끄고 GPS 수신 API가 같은 update()를 부름
@Component
@ConditionalOnProperty(name = "ddip.delivery.simulation-enabled", havingValue = "true", matchIfMissing = true)
public class RobotMovementSimulator {

    private static final List<DeliveryStatus> MOVING = List.of(DeliveryStatus.ASSIGNED, DeliveryStatus.DELIVERING);

    private final DeliveryRepository deliveryRepository;
    private final RobotLocationService robotLocationService;
    private final RouteService routeService;
    private final RobotSpeed robotSpeed;
    private final double intervalSeconds; // 한 주기 시간(초)

    public RobotMovementSimulator(DeliveryRepository deliveryRepository,
            RobotLocationService robotLocationService,
            RouteService routeService,
            RobotSpeed robotSpeed,
            @Value("${ddip.delivery.move-interval-ms}") long moveIntervalMs) {
        this.deliveryRepository = deliveryRepository;
        this.robotLocationService = robotLocationService;
        this.routeService = routeService;
        this.robotSpeed = robotSpeed;
        this.intervalSeconds = moveIntervalMs / 1000.0;
    }

    @Scheduled(fixedDelayString = "${ddip.delivery.move-interval-ms}")
    public void move() {
        List<DeliveryEntity> moving = deliveryRepository.findByStatusIn(MOVING);
        for (DeliveryEntity delivery : moving) {
            RobotEntity robot = delivery.getRobot();
            if (robot == null) {
                continue;
            }
            LatLng from = robotLocationService.current(robot);
            LatLng to = robotLocationService.targetOf(delivery);
            Route route = routeService.routeOf(delivery, from, to);   // 단계 시작 때만 경로 API 호출

            // 실제 시간 기준으로 이동: 1초 주기 × 배속 20 = 실제 20초만큼 (#121)
            // 보도 로봇 1.6m/s면 32m. 횡단보도 신호 대기·감속 구간이 있으면 그만큼 덜 감
            double realSeconds = intervalSeconds * robotSpeed.timeScale();
            double realMps = robotSpeed.realMetersPerSecond();
            LatLng next = route.advance(from, realSeconds, realMps);
            robotLocationService.update(delivery, next);
        }
    }
}