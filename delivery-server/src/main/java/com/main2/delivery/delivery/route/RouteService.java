package com.main2.delivery.delivery.route;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

import lombok.RequiredArgsConstructor;

// 배달별 지금 단계의 경로 보관 (#109)
// 경로 API는 단계가 시작될 때 한 번만 부름 (배달 1건에 2번: 가게로, 고객 집으로). 매초 부르지 않음
// 경로를 만들 때 구간 속도 배수·횡단보도 대기를 미리 정해 둠 (#121)
@Service
@RequiredArgsConstructor
public class RouteService {

    private final RouteProvider routeProvider;
    private final SpeedRules speedRules;
    private final RouteCache routeCache;   // 관제·추적 화면용 경로 저장 (#53)

    // 배달 id → 지금 단계의 경로. 서버 메모리 (재시작하면 지금 위치에서 다시 받음)
    private final Map<Long, Route> routes = new ConcurrentHashMap<>();

    // 로봇 id → 거점 복귀 경로 (#128). 배달이 없어서 로봇 번호로 따로 보관
    private final Map<Long, Route> returnRoutes = new ConcurrentHashMap<>();

    // 이 배달의 지금 단계 경로. 없거나 단계가 바뀌었으면 새로 받음
    public Route routeOf(DeliveryEntity delivery, LatLng from, LatLng to) {
        Route route = routes.get(delivery.getId());
        if (route != null && route.isFor(delivery.getStatus())) {
            return route;
        }
        Route newRoute = buildRoute(delivery, from, to);
        routes.put(delivery.getId(), newRoute);
        return newRoute;
    }

    // 남은 시간 계산용. 경로가 아직 없으면 null (그때는 직선거리로)
    public Route find(Long deliveryId) {
        return routes.get(deliveryId);
    }

    // 배달이 끝나면 정리
    public void clear(Long deliveryId) {
        routes.remove(deliveryId);
        routeCache.delete(deliveryId);
    }

    // 거점 복귀 경로 (#128). 복귀를 시작할 때 한 번만 경로 API를 부름
    // 길 종류 감속은 배달과 같게, 횡단보도 신호 대기는 뺌 (대기 시드가 배달 번호 기준이라. 복귀는 시연 핵심이 아니어서 단순하게)
    public Route returnRouteOf(RobotEntity robot, LatLng from, LatLng hub) {
        Route route = returnRoutes.get(robot.getId());
        if (route != null) {
            return route;
        }
        List<RoutePoint> points = new ArrayList<>();
        points.add(new RoutePoint(from, PathKind.NORMAL, false));
        Optional<List<RoutePoint>> road = routeProvider.find(robot.getType(), from, hub);
        if (road.isPresent()) {
            points.addAll(road.get());
        }
        points.add(new RoutePoint(hub, PathKind.NORMAL, false));

        double[] speedFactors = new double[points.size()];
        int[] waitSeconds = new int[points.size()];   // 전부 0
        for (int k = 0; k < points.size(); k++) {
            speedFactors[k] = speedRules.factor(points.get(k).kind());
        }
        Route newRoute = new Route(null, points, speedFactors, waitSeconds);
        returnRoutes.put(robot.getId(), newRoute);
        return newRoute;
    }

    // 진행 중인 거점 복귀 경로. 없으면 null (그때 거점을 읽어 새로 만듦)
    public Route findReturn(Long robotId) {
        return returnRoutes.get(robotId);
    }

    // 거점 도착하면 정리
    public void clearReturn(Long robotId) {
        returnRoutes.remove(robotId);
    }

    // 출발 위치 + 길 점들 + 목적지. 길을 못 찾으면 출발 → 목적지 직선 (배수 1, 대기 없음)
    // 티맵 경로는 가장 가까운 길에서 시작·끝나므로 앞뒤에 실제 위치를 붙여 정확히 목적지에서 끝나게
    private Route buildRoute(DeliveryEntity delivery, LatLng from, LatLng to) {
        List<RoutePoint> points = new ArrayList<>();
        points.add(new RoutePoint(from, PathKind.NORMAL, false));
        Optional<List<RoutePoint>> road = routeProvider.find(delivery.getRobot().getType(), from, to);
        if (road.isPresent()) {
            points.addAll(road.get());
        }
        points.add(new RoutePoint(to, PathKind.NORMAL, false));

        double[] speedFactors = new double[points.size()];
        int[] waitSeconds = new int[points.size()];
        for (int k = 0; k < points.size(); k++) {
            RoutePoint point = points.get(k);
            speedFactors[k] = speedRules.factor(point.kind());
            waitSeconds[k] = speedRules.waitSeconds(delivery.getId(), delivery.getStatus(), k, point);
        }
        routeCache.save(delivery, points);   // 관제·추적 화면용 (단계마다 한 번)
        return new Route(delivery.getStatus(), points, speedFactors, waitSeconds);
    }
}