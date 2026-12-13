package com.main2.delivery.delivery.route;

import java.util.List;
import java.util.Optional;

import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.RobotType;

// 경로 찾기 방법 (#109). 
// 못 찾으면 empty → 부르는 쪽(RouteService)이 직선으로 대신함
public interface RouteProvider {

    // from → to 사이 길을 따라 찍힌 좌표들 (from·to 자체는 빠져 있을 수 있음)
    Optional<List<LatLng>> find(RobotType type, LatLng from, LatLng to);
}