package com.main2.delivery.customer.service.eta;

import com.main2.delivery.core.event.RobotLocation;

// 도착 예측 3가지. 모두 "고객 집까지 남은 시간(초, 시연 배속 기준)"
// 속도는 따로 설정하지 않고 배달 서버가 준 값에서 꺼냄 → 배달 서버의 기본 속도와 항상 같음
// (같아야 남는 오차가 "길 때문"인 것만 됨)
public final class EtaPredictor {
    private EtaPredictor(){
    }
    
    // 배달 서버 속도 =  경로 남은 거리 / 배달 서버가 계산한 남은 시간
    public static double metersPerSecond(RobotLocation location){
        if(location.remainingSeconds() <= 0 || location.routeRemainingMeters() <= 0){
            return 0;
        }
        return location.routeRemainingMeters() / location.remainingSeconds();
    }

    // waitSeconds = 횡단보도 하나의 평균 신호 대기 (시연 배속 기준, 실제 45초 / 배속)
    public static double predict(EtaVariant variant, RobotLocation location, double waitSeconds){
        double mps = metersPerSecond(location);
        if(mps <= 0){
            return 0;   // 거의 도착 (남은시간이 0초)
        }
        return switch (variant) {
            case P1_STRAIGHT -> location.straightRemainingMeters() / mps;
            case P2_ROUTE -> location.routeRemainingMeters() / mps;
            case P3_CROSSWALK -> location.routeRemainingMeters() / mps
                    + location.remainingCrosswalks() * waitSeconds;
        };
    }
}
