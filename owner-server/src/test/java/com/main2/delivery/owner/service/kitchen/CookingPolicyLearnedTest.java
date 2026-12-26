package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingRequestMode;

// 매장 학습 적용 매장의 시간 정책 (DUDU-116 매장별 학습): 원본 P50으로 판정하고 안내시간만 분 단위로 올림
class CookingPolicyLearnedTest {

    @ParameterizedTest(name = "{0} P50 {1} 조리 중 {2} → {3} {4}분")
    @CsvSource({
            "NORMAL,20,0,MANUAL,20",
            "AUTO,20,0,AUTO_ELIGIBLE,20",
            "BUSY,20,0,AUTO_ELIGIBLE,20",
            "AUTO,15,0,AUTO_ELIGIBLE,15",
            "BUSY,35,0,AUTO_ELIGIBLE,35",
            "AUTO,58,0,AUTO_ELIGIBLE,58",
            "BUSY,59,0,AUTO_ELIGIBLE,59",
            "BUSY,60,0,AUTO_ELIGIBLE,60",
            "AUTO,60,0,AUTO_ELIGIBLE,60",
            "AUTO,60.01,0,REVIEW,60",
            "BUSY,60.01,0,RESTRICTED,60",
            "NORMAL,60.01,0,MANUAL,61",
            "AUTO,20,9,AUTO_ELIGIBLE,20",
            "AUTO,20,10,REVIEW,20",
            "BUSY,20,10,RESTRICTED,20",
            "BUSY,20,11,RESTRICTED,20",
            "AUTO,20.2,0,AUTO_ELIGIBLE,21",
            "AUTO,22,3,AUTO_ELIGIBLE,22",
            "BUSY,22,3,AUTO_ELIGIBLE,22",
            "AUTO,20.001,0,AUTO_ELIGIBLE,21",
            "BUSY,59.999,9,AUTO_ELIGIBLE,60",
            "AUTO,60.001,9,REVIEW,60",
            "BUSY,60.001,9,RESTRICTED,60",
            "NORMAL,2,0,MANUAL,5"
    })
    void learned(CookingRequestMode mode, double p50, int cooking, CookingDecision decision, int minutes) {
        CookingPolicy.Result r = CookingPolicy.learned(mode, cooking, p50);
        assertThat(r.decision()).isEqualTo(decision);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
    }

    @Test
    @DisplayName("기존 공통 모델 정책은 그대로: 5분 반올림, 여유 없음, 최대 60분")
    void commonUnchanged() {
        assertThat(CookingPolicy.decide(CookingRequestMode.AUTO, 0, 20).displayMinutes()).isEqualTo(20);
        assertThat(CookingPolicy.decide(CookingRequestMode.AUTO, 0, 58).displayMinutes()).isEqualTo(60);
    }

    @Test
    @DisplayName("예측값이 이상하면 예외 (호출한 쪽이 공통 경로로)")
    void invalid() {
        assertThatThrownBy(() -> CookingPolicy.learned(CookingRequestMode.AUTO, 0, Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
