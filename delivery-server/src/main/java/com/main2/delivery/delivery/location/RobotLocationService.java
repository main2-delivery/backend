package com.main2.delivery.delivery.location;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.delivery.route.Route;
import com.main2.delivery.delivery.route.RouteService;
import com.main2.delivery.delivery.service.DeliveryService;
import com.main2.delivery.delivery.service.RobotService;

import lombok.extern.slf4j.Slf4j;

// 로봇 위치가 들어왔을 때 할 일을 한 곳에 모음
// 위치 출처: 지금은 이동 시뮬레이터, 실제 로봇이 붙으면 GPS 수신 API가 같은 update()를 부름
// 이동 중 위치는 메모리에만 두고, DB에는 단계가 바뀔 때만 저장 (출발: 가게 좌표, 완료: 고객 집 좌표, 거점 도착: 거점 좌표)
// 거점 복귀(#128)도 같은 위치·이동 거리 맵을 씀 → 복귀하며 쓴 배터리도 도착 때 한 번에 차감
@Slf4j
@Service
public class RobotLocationService {

    private final DeliveryService deliveryService;
    private final RobotService robotService;
    private final RobotLocationPublisher robotLocationPublisher;
    private final RouteService routeService;
    private final RobotSpeed robotSpeed;
    private final double arrivalRadiusM;

    // 로봇 id -> 지금 위치. 스케줄러와 API가 동시에 볼 수 있어 ConcurrentHashMap
    private final Map<Long, LatLng> positions = new ConcurrentHashMap<>();

    // 로봇 id -> 이번 배달(또는 거점 복귀)에서 지금까지 움직인 거리(m). 완료·거점 도착 때 배터리 차감에 씀
    private final Map<Long, Double> travelled = new ConcurrentHashMap<>();

    public RobotLocationService(DeliveryService deliveryService,
            RobotService robotService,
            RobotLocationPublisher robotLocationPublisher,
            RouteService routeService,
            RobotSpeed robotSpeed,
            @Value("${ddip.delivery.arrival-radius-m}") double arrivalRadiusM) {
        this.deliveryService = deliveryService;
        this.robotService = robotService;
        this.robotLocationPublisher = robotLocationPublisher;
        this.routeService = routeService;
        this.robotSpeed = robotSpeed;
        this.arrivalRadiusM = arrivalRadiusM;
    }

    // 로봇의 지금 위치: 이동 중이면 메모리, 아니면 DB에 마지막으로 저장된 위치
    public LatLng current(RobotEntity robot) {
        LatLng moving = positions.get(robot.getId());
        if (moving != null) {
            return moving;
        }
        return new LatLng(robot.getLat().doubleValue(), robot.getLng().doubleValue());
    }

    // 지금 단계의 목적지: 배정된 -> 가게, 배달 중 -> 고객 집
    public LatLng targetOf(DeliveryEntity delivery) {
        if (delivery.getStatus() == DeliveryStatus.ASSIGNED) {
            return new LatLng(delivery.getPickupLat().doubleValue(), delivery.getPickupLng().doubleValue());
        }
        return new LatLng(delivery.getDropoffLat().doubleValue(), delivery.getDropoffLng().doubleValue());
    }

    // 위치 하나가 들어왔을 때: 저장 -> 고객 서버로 전송 -> 도착 판정
    public void update(DeliveryEntity delivery, LatLng position) {
        RobotEntity robot = delivery.getRobot();
        LatLng before = current(robot);
        double step = GeoMath.meters(before.lat(), before.lng(), position.lat(), position.lng());
        travelled.merge(robot.getId(), step, (sum, add) -> sum + add);
        positions.put(robot.getId(), position);
        publish(delivery, robot, position);

        LatLng target = targetOf(delivery);
        double remaining = GeoMath.meters(position.lat(), position.lng(), target.lat(), target.lng());
        // 좌표가 딱 같을 때가 아니라 반경 안이면 도착 (실제 GPS는 몇~수십 m씩 흔들림)
        if (remaining <= arrivalRadiusM) {
            arrive(delivery, robot);
        }
    }

    // 거점 복귀 중 위치 하나 (#128): 저장 -> 관제 화면으로 전송 -> 거점 도착 판정
    public void updateReturning(RobotEntity robot, LatLng position, Route route) {
        LatLng before = current(robot);
        double step = GeoMath.meters(before.lat(), before.lng(), position.lat(), position.lng());
        travelled.merge(robot.getId(), step, (sum, add) -> sum + add);
        positions.put(robot.getId(), position);
        publishReturn(robot, position, route);

        LatLng hub = route.destination();
        double remaining = GeoMath.meters(position.lat(), position.lng(), hub.lat(), hub.lng());
        if (remaining > arrivalRadiusM) {
            return;
        }
        try {
            robotService.arriveHub(robot.getId(), hub, travelled.getOrDefault(robot.getId(), 0.0));
            travelled.remove(robot.getId());
            positions.remove(robot.getId()); // 이제 DB(거점 좌표)가 기준
            routeService.clearReturn(robot.getId());
            log.info("거점 도착, 충전 시작 robotId={}", robot.getId());
        } catch (ObjectOptimisticLockingFailureException | BusinessException e) {
            log.warn("거점 도착 처리 실패, 다음 주기에 다시 판정 robotId={} : {}", robot.getId(), e.getMessage());
        }
    }

    private void arrive(DeliveryEntity delivery, RobotEntity robot) {
        Long orderId = delivery.getOrder().getId();
        try {
            if (delivery.getStatus() == DeliveryStatus.ASSIGNED) {
                deliveryService.start(orderId);
                log.info("가게 도착, 배달 출발 orderId={} robotId={}", orderId, robot.getId());
            } else if (delivery.getStatus() == DeliveryStatus.DELIVERING) {
                deliveryService.complete(orderId, travelled.getOrDefault(robot.getId(), 0.0));
                travelled.remove(robot.getId()); // 완료가 성공했을 때만 지움 (실패하면 다음 주기에 같은 거리로 다시)
                positions.remove(robot.getId()); // 이제 DB(고객 집 좌표)가 기준. 다음 배차는 여기서 출발
                routeService.clear(delivery.getId());
                log.info("고객 도착, 배달 완료 orderId={} robotId={}", orderId, robot.getId());
            }
        } catch (ObjectOptimisticLockingFailureException | BusinessException e) {
            // 수동 API로 먼저 단계를 넘긴 경우 등. 다음 주기에 최신 상태로 다시 판정
            log.warn("도착 처리 실패, 다음 주기에 다시 판정 orderId={} : {}", orderId, e.getMessage());
        }
    }

    // 고객 추적 화면용 위치 전송. 남은 시간 = 고객 집까지 남은 거리 / 시연 속도
    // 도착 예측 비교용(고객 서버)으로 경로 거리·직선 거리·남은 횡단보도 수도 같이 보냄
    private void publish(DeliveryEntity delivery, RobotEntity robot, LatLng position) {
        boolean toStore = delivery.getStatus() == DeliveryStatus.ASSIGNED;
        double remainingMeters = remainingToTarget(delivery, position);
        double straightMeters = toStore
                ? GeoMath.meters(position.lat(), position.lng(),
                        delivery.getPickupLat().doubleValue(), delivery.getPickupLng().doubleValue())
                : GeoMath.meters(position.lat(), position.lng(),
                        delivery.getDropoffLat().doubleValue(), delivery.getDropoffLng().doubleValue());
        if (toStore) {
            // 가게까지 + 가게에서 고객 집까지 (뒤쪽 경로는 아직 안 받아서 직선거리)
            double storeToCustomer = GeoMath.meters(delivery.getPickupLat(), delivery.getPickupLng(),
                    delivery.getDropoffLat(), delivery.getDropoffLng());
            remainingMeters += storeToCustomer;
            straightMeters += storeToCustomer;
        }
        // 남은 횡단보도 수: 경로가 있으면 경로 기준 (고객 서버 P3 도착 예측 입력), 없으면 0
        Route route = routeService.find(delivery.getId());
        int remainingCrosswalks = (route != null && route.isFor(delivery.getStatus())) ? route.remainingCrosswalks() : 0;

        double metersPerSecond = robotSpeed.demoMetersPerSecond(robot.getType());
        robotLocationPublisher.publish(new RobotLocation(
                delivery.getOrder().getId(),
                robot.getId(),
                robot.getName(),
                position.lat(),
                position.lng(),
                toStore ? RobotLocation.TO_STORE : RobotLocation.TO_CUSTOMER,
                Math.round(remainingMeters / metersPerSecond),
                remainingMeters,
                straightMeters,
                remainingCrosswalks,
                Instant.now()));
    }

    // 관제 화면용 복귀 위치 전송 (#128). 주문이 없으니 orderId null, 단계 TO_HUB
    private void publishReturn(RobotEntity robot, LatLng position, Route route) {
        LatLng hub = route.destination();
        double remainingMeters = route.remainingMeters(position);
        double straightMeters = GeoMath.meters(position.lat(), position.lng(), hub.lat(), hub.lng());
        double metersPerSecond = robotSpeed.demoMetersPerSecond(robot.getType());
        robotLocationPublisher.publishReturn(new RobotLocation(
                null,
                robot.getId(),
                robot.getName(),
                position.lat(),
                position.lng(),
                RobotLocation.TO_HUB,
                Math.round(remainingMeters / metersPerSecond),
                remainingMeters,
                straightMeters,
                0,
                Instant.now()));
    }

    // 지금 단계 목적지까지 남은 거리: 경로가 있으면 길을 따라, 없으면(GPS 연동 등) 직선
    private double remainingToTarget(DeliveryEntity delivery, LatLng position) {
        Route route = routeService.find(delivery.getId());
        if (route != null && route.isFor(delivery.getStatus())) {
            return route.remainingMeters(position);
        }
        LatLng target = targetOf(delivery);
        return GeoMath.meters(position.lat(), position.lng(), target.lat(), target.lng());
    }
}