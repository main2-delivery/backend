package com.main2.delivery.delivery.route;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.RobotType;

import lombok.extern.slf4j.Slf4j;

// 티맵 경로 API로 길 찾기 (#109)
// 보도 로봇 → 보행자 경로 (인도·횡단보도), 차도 로봇 → 자동차 경로
// 보행자 경로는 횡단보도 지점·길 종류도 같이 꺼냄 (속도 시뮬레이션, #121)
// 키가 없거나 호출이 실패하면 empty (직선으로 대신함). 원인은 로그에
@Slf4j
@Component
public class TmapRouteProvider implements RouteProvider {

    private static final String TMAP_URL = "https://apis.openapi.sk.com";
    private static final String PEDESTRIAN_PATH = "/tmap/routes/pedestrian?version=1";
    private static final String CAR_PATH = "/tmap/routes?version=1";
    private static final String WGS84 = "WGS84GEO";   // 일반 위도·경도 좌표계 (카카오맵·DB와 같음)

    private final String appKey;
    private final RestClient restClient;

    public TmapRouteProvider(@Value("${tmap.app-key:}") String appKey) {
        this.appKey = appKey;
        // 배차·이동 스케줄러 스레드에서 부르므로 오래 기다리지 않게
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(TMAP_URL)
                .requestFactory(factory)
                .build();
    }

    @Override
    public Optional<List<RoutePoint>> find(RobotType type, LatLng from, LatLng to) {
        if (appKey.isBlank()) {
            log.debug("tmap.app-key 가 비어 있어 직선으로 이동");
            return Optional.empty();
        }
        String path = type == RobotType.ROAD ? CAR_PATH : PEDESTRIAN_PATH;

        // 티맵은 X = 경도, Y = 위도
        Map<String, Object> body = new HashMap<>();
        body.put("startX", from.lng());
        body.put("startY", from.lat());
        body.put("endX", to.lng());
        body.put("endY", to.lat());
        body.put("reqCoordType", WGS84);
        body.put("resCoordType", WGS84);
        body.put("startName", "start");   // 보행자 경로는 출발·도착 이름이 필수
        body.put("endName", "end");

        try {
            TmapRouteResponse response = restClient.post()
                    .uri(path)
                    .header("appKey", appKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(TmapRouteResponse.class);
            List<RoutePoint> points = toPoints(response, type);
            if (points.isEmpty()) {
                log.warn("티맵 경로 없음 type={} from={} to={}", type, from, to);
                return Optional.empty();
            }
            int crosswalks = 0;
            for (RoutePoint point : points) {
                if (point.crosswalk()) {
                    crosswalks++;
                }
            }
            log.info("티맵 경로 type={} 점 {}개 횡단보도 {}개", type, points.size(), crosswalks);
            return Optional.of(points);
        } catch (RestClientException e) {
            log.warn("티맵 경로 호출 실패 type={} : {}", type, e.getMessage());
            return Optional.empty();
        }
    }

    // LineString 좌표를 순서대로 이어 붙이고, 그 길의 종류를 점마다 붙임
    // 횡단보도 Point는 앞 길의 끝점과 같은 자리라서 "마지막으로 넣은 점"에 횡단보도 표시
    private List<RoutePoint> toPoints(TmapRouteResponse response, RobotType type) {
        List<RoutePoint> points = new ArrayList<>();
        if (response == null) {
            return points;
        }
        boolean sidewalk = type != RobotType.ROAD;   // 횡단보도·길 종류 코드는 보행자 경로 기준
        boolean crosswalkAhead = false;              // 아직 점이 없을 때 만난 횡단보도 → 첫 점에 붙임

        for (TmapRouteResponse.Feature feature : response.getFeatures()) {
            TmapRouteResponse.Geometry geometry = feature.getGeometry();
            TmapRouteResponse.Properties properties = feature.getProperties();
            if (geometry == null) {
                continue;
            }

            if ("Point".equals(geometry.getType())) {
                if (sidewalk && properties != null && isCrosswalk(properties.getTurnType())) {
                    if (points.isEmpty()) {
                        crosswalkAhead = true;
                    } else {
                        int last = points.size() - 1;
                        RoutePoint point = points.get(last);
                        points.set(last, new RoutePoint(point.position(), point.kind(), true));
                    }
                }
                continue;
            }

            if (!"LineString".equals(geometry.getType())) {
                continue;
            }
            PathKind kind = sidewalk ? kindOf(properties) : PathKind.NORMAL;
            for (Object item : geometry.getCoordinates()) {
                // item = [경도, 위도]
                if (item instanceof List<?> pair && pair.size() >= 2
                        && pair.get(0) instanceof Number lng && pair.get(1) instanceof Number lat) {
                    points.add(new RoutePoint(new LatLng(lat.doubleValue(), lng.doubleValue()), kind, crosswalkAhead));
                    crosswalkAhead = false;
                }
            }
        }
        return points;
    }

    // 211 횡단보도, 212 좌측, 213 우측, 214~217 방향별 횡단보도
    private boolean isCrosswalk(Integer turnType) {
        return turnType != null && turnType >= 211 && turnType <= 217;
    }

    // 육교(12)·지하보도(14)·계단(17) → 크게 감속, 차도·인도 분리 안 된 길(roadType 22) → 감속
    // 코드는 실제 응답을 찍어 안내 문구와 대조해 확인할 것
    private PathKind kindOf(TmapRouteResponse.Properties properties) {
        if (properties == null) {
            return PathKind.NORMAL;
        }
        String facility = properties.getFacilityType();
        if ("12".equals(facility) || "14".equals(facility) || "17".equals(facility)) {
            return PathKind.SLOW;
        }
        Integer roadType = properties.getRoadType();
        if (roadType != null && roadType == 22) {
            return PathKind.SHARED;
        }
        return PathKind.NORMAL;
    }
}