package com.main2.delivery.delivery.route;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;
import lombok.NoArgsConstructor;

// 티맵 경로 API 응답 (GeoJSON FeatureCollection). 경로 좌표만 꺼내 씀 (#109)
// features 하나하나가 Point(출발·회전·도착 지점) 또는 LineString(그 사이 길)
// 좌표는 [경도, 위도] 순서 (x = 경도, y = 위도)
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
    }

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Geometry {
        private String type;                // "Point" / "LineString"
        // Point면 [경도, 위도], LineString이면 [[경도, 위도], [경도, 위도], ...] 라서 Object로 받음
        private List<Object> coordinates = new ArrayList<>();
    }
}