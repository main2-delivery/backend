package com.main2.delivery.customer.service.eta;

// 도착 예측 방식 3가지 (같은 배달에 동시에 적용해서 비교함)
public enum EtaVariant {
    P1_STRAIGHT,    // 직선거리 + 속도
    P2_ROUTE,       // 티맵 경로 거리 + 속도
    P3_CROSSWALK;   // 경로가리 + 속도 + 남은 횡단보도 X 평균 신호 대기

    // Redis 키 db에 쓰는 짧은 이름 (p1,p2,p3)
    public String key() {
        return name().substring(0,2).toLowerCase();
    }
}
