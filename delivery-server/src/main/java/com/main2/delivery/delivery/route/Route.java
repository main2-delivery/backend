package com.main2.delivery.delivery.route;

import java.util.List;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryStatus;

// 배달 한 단계(가게로 / 고객 집으로)의 경로 = 순서대로 이어진 좌표들 (#109)
// 로봇은 "다음 점" 쪽으로만 움직이고, 점에 닿으면 그다음 점으로 넘어감. 마지막 점이 목적지
public class Route {

    private final DeliveryStatus phase;     // 어느 단계의 경로인지 (ASSIGNED: 가게로, DELIVERING: 고객 집으로)
    private final List<LatLng> points;      // 첫 점 = 출발 위치, 마지막 점 = 목적지
    private int next = 1;                   // 다음에 갈 점의 번호

    public Route(DeliveryStatus phase, List<LatLng> points) {
        this.phase = phase;
        this.points = points;
    }

    // 이 단계의 경로가 맞는지 (단계가 바뀌면 경로를 새로 받아야 함)
    public boolean isFor(DeliveryStatus status) {
        return phase == status;
    }

    // from에서 경로를 따라 stepMeters만큼 간 위치
    // 한 걸음이 다음 점을 넘으면, 그 점까지 가고 남은 거리로 그다음 점 쪽으로 더 감 (모퉁이를 돌아감)
    public LatLng advance(LatLng from, double stepMeters) {
        LatLng position = from;
        double left = stepMeters;
        while (next < points.size()) {
            LatLng target = points.get(next);
            double gap = GeoMath.meters(position.lat(), position.lng(), target.lat(), target.lng());
            if (gap > left) {
                return GeoMath.moveToward(position.lat(), position.lng(), target.lat(), target.lng(), left);
            }
            position = target;  // 이 점에 도착
            left -= gap;
            next++;
        }
        return position;        // 끝까지 옴 = 목적지
    }

    // 지금 위치에서 경로를 따라 목적지까지 남은 거리 (미터)
    public double remainingMeters(LatLng position) {
        if (next >= points.size()) {
            return 0;
        }
        LatLng nextPoint = points.get(next);
        double sum = GeoMath.meters(position.lat(), position.lng(), nextPoint.lat(), nextPoint.lng());
        for (int i = next; i < points.size() - 1; i++) {
            LatLng a = points.get(i);
            LatLng b = points.get(i + 1);
            sum += GeoMath.meters(a.lat(), a.lng(), b.lat(), b.lng());
        }
        return sum;
    }
}