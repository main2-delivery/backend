package com.main2.delivery.common.util;

import java.math.BigDecimal;

import com.main2.delivery.common.geocode.GeoPoint;

// 위도·경도 계산 (하버사인 거리, 직선 이동)
// 배달 서버의 배차(가까운 로봇)와 이동 시뮬레이션이 같이 씀
public class GeoMath {

    private static final double EARTH_RADIUS_M = 6_371_000;

    private GeoMath() {
    }

    // 두 점 사이 거리 (미터)
    public static double meters(double lat1, double lng1, double lat2, double lng2){
        
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_RADIUS_M * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    // DB 좌표(BigDecimal)용
    public static double meters(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        return meters(lat1.doubleValue(), lng1.doubleValue(), lat2.doubleValue(), lng2.doubleValue());
    }

    // from에서 to 쪽으로 stepMeters만큼 직선 이동한 위치. 남은 거리보다 많이 가면 to에 도착
    // 시내 몇 km 거리라 위도,경도를 비율로 나눠도 오차가 작음
    public static GeoPoint moveToward(double fromLat, double fromLng, double toLat, double toLng, double stepMeters){
        double remaining = meters(fromLat, fromLng, toLat, toLng);
        if (remaining <= stepMeters || remaining == 0) {
            return new GeoPoint(toLat, toLng);
        }
        double ratio = stepMeters / remaining;
        double lat = fromLat + (toLat - fromLat) * ratio;
        double lng = fromLng + (toLng - fromLng) * ratio;
        return  new GeoPoint(lat, lng);
    }

    // 좌표 한 점 (계산 결과용 값)
    public record GeoPoint(double lat, double lng) {
    }
}
