package com.main2.delivery.core.event;

import java.util.List;

// 배달 경로 (배달 서버 → Redis → 관리자 관제·고객 추적, #53)
// 단계(가게로 / 고객에게)가 시작될 때 배달 서버가 한 번 만들어 저장. 다음 단계가 되면 덮어쓰고, 배달 완료면 지움
// points: [위도, 경도] 목록. 첫 점 = 단계 시작 위치, 마지막 점 = 목적지 (티맵 길을 못 찾으면 두 점 = 직선)
public record DeliveryRoute(
        Long deliveryId,
        String phase,            // TO_STORE / TO_CUSTOMER (RobotLocation 과 같은 값)
        List<double[]> points
) {
    public static final String KEY_PREFIX = "ddip:route:";

    public static String key(Long deliveryId) {
        return KEY_PREFIX + deliveryId;
    }
}
