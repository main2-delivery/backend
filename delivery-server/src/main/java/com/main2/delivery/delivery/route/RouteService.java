package com.main2.delivery.delivery.route;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryEntity;

import lombok.RequiredArgsConstructor;

// 배달별 지금 단계의 경로 보관 (#109)
// 경로 API는 단계가 시작될 때 한 번만 부름 (배달 1건에 2번: 가게로, 고객 집으로). 매초 부르지 않음
@Service
@RequiredArgsConstructor
public class RouteService {

    private final RouteProvider routeProvider;

    // 배달 id → 지금 단계의 경로. 서버 메모리 (재시작하면 지금 위치에서 다시 받음)
    private final Map<Long, Route> routes = new ConcurrentHashMap<>();

    // 이 배달의 지금 단계 경로. 없거나 단계가 바뀌었으면 새로 받음
    public Route routeOf(DeliveryEntity delivery, LatLng from, LatLng to) {
        Route route = routes.get(delivery.getId());
        if (route != null && route.isFor(delivery.getStatus())) {
            return route;
        }
        Route newRoute = new Route(delivery.getStatus(), pointsOf(delivery, from, to));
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
    }

    // 출발 위치 + 길 좌표들 + 목적지. 길을 못 찾으면 출발 → 목적지 직선
    // 티맵 경로는 가장 가까운 길에서 시작·끝나므로 앞뒤에 실제 위치를 붙여 정확히 목적지에서 끝나게
    private List<LatLng> pointsOf(DeliveryEntity delivery, LatLng from, LatLng to) {
        List<LatLng> points = new ArrayList<>();
        points.add(from);
        Optional<List<LatLng>> road = routeProvider.find(delivery.getRobot().getType(), from, to);
        if (road.isPresent()) {
            points.addAll(road.get());
        }
        points.add(to);
        return points;
    }
}