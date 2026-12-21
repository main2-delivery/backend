package com.main2.delivery.delivery.route;

import com.main2.delivery.common.util.GeoMath.LatLng;

// 경로 위 점 하나 (#121)
// kind = 직전 점에서 이 점까지 오는 길의 종류, crosswalk = 이 점에서 횡단보도를 건넘 (신호 대기)
public record RoutePoint(LatLng position, PathKind kind, boolean crosswalk) {
}