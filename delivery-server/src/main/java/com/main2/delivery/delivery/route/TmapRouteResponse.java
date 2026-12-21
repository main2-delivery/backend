package com.main2.delivery.delivery.route;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;
import lombok.NoArgsConstructor;

// 티맵 경로 API 응답 (GeoJSON FeatureCollection) (#109)
// features 하나하나가 Point(출발·회전·횡단보도 지점) 또는 LineString(그 사이 길)
// 좌표는 [경도, 위도] 순서 (x = 경도, y = 위도)
// properties: 횡단보도·길 종류 (속도 시뮬레이션, #121)
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class TmapRouteResponse {
    private List<Feature> features = new ArrayList<>();

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Feature {
        private Geometry geometry;
        private Properties properties;
    }

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Geometry {
        private String type;                // "Point" / "LineString"
        // Point면 [경도, 위도], LineString이면 [[경도, 위도], [경도, 위도], ...] 라서 Object로 받음
        private List<Object> coordinates = new ArrayList<>();
    }

    // 보행자 경로 기준. 자동차 경로는 코드 뜻이 달라서 보도 로봇일 때만 읽음
    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Properties {
        private Integer turnType;       // Point: 211~217 = 횡단보도
        private Integer roadType;       // LineString: 22 = 차도·인도 분리 안 된 길
        private String facilityType;    // LineString: 12 육교, 14 지하보도, 17 계단 (응답에 "15"처럼 문자열로 옴)
    }
}