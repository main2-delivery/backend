package com.main2.delivery.customer.service.eta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.main2.delivery.core.event.RobotLocation;

class EtaPredictorTest {

    // 시연 속도 32m/s (보도 1.6m/s × 배속 20), 경로 960m → 배달 서버 남은 시간 30초
    private RobotLocation location(double routeMeters, double straightMeters, int crosswalks, long remainingSeconds) {
        return new RobotLocation(1L, 1L, "로봇1", 37.0, 127.0, RobotLocation.TO_CUSTOMER,
                remainingSeconds, routeMeters, straightMeters, crosswalks, Instant.now());
    }

    @Test
    void 속도는_배달서버가_준_거리와_시간에서_꺼낸다() {
        assertThat(EtaPredictor.metersPerSecond(location(960, 640, 0, 30))).isEqualTo(32.0);
    }

    @Test
    void P1은_직선거리_P2는_경로거리로_계산한다() {
        RobotLocation loc = location(960, 640, 2, 30);
        assertThat(EtaPredictor.predict(EtaVariant.P1_STRAIGHT, loc, 2.25)).isCloseTo(20.0, within(0.001));
        assertThat(EtaPredictor.predict(EtaVariant.P2_ROUTE, loc, 2.25)).isCloseTo(30.0, within(0.001));
    }

    @Test
    void P3은_남은_횡단보도마다_평균_대기를_더한다() {
        // 횡단보도 2개 × 평균 대기 2.25초(실제 45초 ÷ 배속 20) = 4.5초 추가
        RobotLocation loc = location(960, 640, 2, 30);
        assertThat(EtaPredictor.predict(EtaVariant.P3_CROSSWALK, loc, 2.25)).isCloseTo(34.5, within(0.001));
    }

    @Test
    void 거의_도착해서_남은시간이_0이면_0() {
        assertThat(EtaPredictor.predict(EtaVariant.P3_CROSSWALK, location(5, 5, 0, 0), 2.25)).isZero();
    }

    @Test
    void 방식별_짧은_이름() {
        assertThat(EtaVariant.P3_CROSSWALK.key()).isEqualTo("p3");
    }
}