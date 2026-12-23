package com.main2.delivery.delivery.route;

import java.util.List;

import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.common.util.GeoMath.LatLng;
import com.main2.delivery.core.entity.DeliveryStatus;

// 배달 한 단계(가게로 / 고객 집으로)의 경로 = 순서대로 이어진 점들 (#109)
// 로봇은 "다음 점" 쪽으로만 움직이고, 점에 닿으면 그다음 점으로 넘어감. 마지막 점이 목적지
// 속도 시뮬레이션 (#121): 구간마다 속도 배수, 횡단보도 점에서는 신호 대기
//   이동을 시간 단위로 계산 → 대기 시간도 시연 배속만큼 같이 줄어듦
public class Route {

    private final DeliveryStatus phase;     // 어느 단계의 경로인지 (ASSIGNED: 가게로, DELIVERING: 고객 집으로, null: 거점 복귀 #128)
    private final List<RoutePoint> points;  // 첫 점 = 출발 위치, 마지막 점 = 목적지
    private final double[] speedFactors;    // [k] = 점 k-1 → k 구간의 속도 배수
    private final int[] waitSeconds;        // [k] = 점 k에 닿으면 멈춰 있는 실제 초 (횡단보도 신호)
    private int next = 1;                   // 다음에 갈 점의 번호
    private double waitLeft = 0;            // 지금 멈춰 있는 남은 실제 초

    public Route(DeliveryStatus phase, List<RoutePoint> points, double[] speedFactors, int[] waitSeconds) {
        this.phase = phase;
        this.points = points;
        this.speedFactors = speedFactors;
        this.waitSeconds = waitSeconds;
    }

    // 이 단계의 경로가 맞는지 (단계가 바뀌면 경로를 새로 받아야 함)
    public boolean isFor(DeliveryStatus status) {
        return phase == status;
    }

    // from에서 realSeconds(실제 시간) 동안 경로를 따라 간 위치. realMps = 로봇 종류의 실제 기본 속도
    // 배속은 부르는 쪽이 realSeconds에 곱해서 넘김 (예: 1초 주기 × 배속 20 = 실제 20초만큼 이동)
    // 한 번에 여러 점을 지나갈 수 있음 (모퉁이를 돌아감, 신호를 기다렸다 건넘)
    public LatLng advance(LatLng from, double realSeconds, double realMps) {
        LatLng position = from;
        double timeLeft = realSeconds;
        while (timeLeft > 0 && next < points.size()) {
            // 신호 대기 중이면 시간만 씀
            if (waitLeft > 0) {
                double waited = Math.min(waitLeft, timeLeft);
                waitLeft -= waited;
                timeLeft -= waited;
                continue;
            }
            LatLng target = points.get(next).position();
            double speed = realMps * speedFactors[next];
            double gap = GeoMath.meters(position.lat(), position.lng(), target.lat(), target.lng());
            double need = gap / speed;   // 다음 점까지 걸리는 시간
            if (need > timeLeft) {
                return GeoMath.moveToward(position.lat(), position.lng(), target.lat(), target.lng(), speed * timeLeft);
            }
            position = target;           // 이 점에 도착
            timeLeft -= need;
            waitLeft = waitSeconds[next];
            next++;
        }
        return position;                 // 끝까지 옴 = 목적지 (또는 이번 시간을 신호 대기로 다 씀)
    }

    // 목적지 = 마지막 점 (거점 복귀 도착 판정용, #128)
    public LatLng destination() {
        return points.get(points.size() - 1).position();
    }

    // 지금 위치에서 경로를 따라 목적지까지 남은 거리 (미터)
    public double remainingMeters(LatLng position) {
        if (next >= points.size()) {
            return 0;
        }
        LatLng nextPoint = points.get(next).position();
        double sum = GeoMath.meters(position.lat(), position.lng(), nextPoint.lat(), nextPoint.lng());
        for (int i = next; i < points.size() - 1; i++) {
            LatLng a = points.get(i).position();
            LatLng b = points.get(i + 1).position();
            sum += GeoMath.meters(a.lat(), a.lng(), b.lat(), b.lng());
        }
        return sum;
    }

    // 아직 안 건넌 횡단보도 수 (지금 신호 기다리는 곳 포함). 스위치와 상관없이 경로 기준 (현우 보정 입력용)
    public int remainingCrosswalks() {
        int count = waitLeft > 0 ? 1 : 0;
        for (int i = next; i < points.size(); i++) {
            if (points.get(i).crosswalk()) {
                count++;
            }
        }
        return count;
    }
}