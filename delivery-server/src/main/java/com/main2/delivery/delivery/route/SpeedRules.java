package com.main2.delivery.delivery.route;

import java.util.Objects;
import java.util.Random;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.DeliveryStatus;

// 속도 시뮬레이션 규칙 (#121): 길 종류별 속도 배수, 횡단보도 신호 대기
// 스위치(ddip.delivery.realistic-speed.enabled)가 꺼져 있으면 배수 1, 대기 0 → 예전 고정 속도와 같음
// 거점별 속도를 따로 정하지 않음: 길 구성(횡단보도 수, 길 종류)에 따라 거점마다 자연스럽게 달라짐
@Component
public class SpeedRules {

    private final boolean enabled;
    private final double sharedFactor;
    private final double slowFactor;
    private final int crosswalkMaxWaitSeconds;

    public SpeedRules(@Value("${ddip.delivery.realistic-speed.enabled:false}") boolean enabled,
            @Value("${ddip.delivery.realistic-speed.shared-road-factor:0.7}") double sharedFactor,
            @Value("${ddip.delivery.realistic-speed.slow-path-factor:0.3}") double slowFactor,
            @Value("${ddip.delivery.realistic-speed.crosswalk-max-wait-seconds:90}") int crosswalkMaxWaitSeconds) {
        this.enabled = enabled;
        this.sharedFactor = sharedFactor;
        this.slowFactor = slowFactor;
        this.crosswalkMaxWaitSeconds = crosswalkMaxWaitSeconds;
    }

    // 이 길에서의 속도 배수 (1.0 = 기본 속도)
    public double factor(PathKind kind) {
        if (!enabled) {
            return 1.0;
        }
        return switch (kind) {
            case SHARED -> sharedFactor;
            case SLOW -> slowFactor;
            case NORMAL -> 1.0;
        };
    }

    // 이 점에서 멈춰 있는 실제 시간(초). 횡단보도면 0 ~ 최대값 사이
    // 시드 = 배달 id + 단계 + 점 번호 → 같은 배달의 같은 횡단보도는 몇 번 다시 계산해도 같은 대기 (재현 가능)
    public int waitSeconds(Long deliveryId, DeliveryStatus phase, int index, RoutePoint point) {
        if (!enabled || !point.crosswalk()) {
            return 0;
        }
        Random random = new Random(Objects.hash(deliveryId, phase.name(), index));
        return random.nextInt(crosswalkMaxWaitSeconds + 1);
    }
}