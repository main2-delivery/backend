package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingRequestMode;

// 모드 3개 판정 경계값 (DUDU-118·119)
class CookingPolicyTest {

    @ParameterizedTest(name = "바쁨 P75={0} 조리중={1} → {2}분 {3}")
    @DisplayName("바쁨 모드: P75 5분 단위 올림, 60분 이하·조리 중 10건 미만만 자동 접수, 나머지는 주문 폭주(자동 거절)")
    @CsvSource({
            "18.32, 0, 20, AUTO_ELIGIBLE",
            "60,    9, 60, AUTO_ELIGIBLE",
            "60.01, 0, 60, RESTRICTED",
            "80,    0, 60, RESTRICTED",
            "20,   10, 20, RESTRICTED",
            "1,     0,  5, AUTO_ELIGIBLE"
    })
    void busy(double p75, int cooking, int minutes, CookingDecision decision) {
        CookingPolicy.Result r = CookingPolicy.decide(CookingRequestMode.BUSY, cooking, 10, p75);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
        assertThat(r.decision()).isEqualTo(decision);
    }

    @ParameterizedTest(name = "자동 접수 P50={0} → {1}분 {2}")
    @DisplayName("자동 접수 모드: P50 반올림 60분 이하면 자동 접수, 넘으면 점주가 직접 (조리 중 건수는 안 봄)")
    @CsvSource({"17.5, 20, AUTO_ELIGIBLE", "62.4, 60, AUTO_ELIGIBLE", "62.5, 60, REVIEW", "90, 60, REVIEW"})
    void auto(double p50, int minutes, CookingDecision decision) {
        CookingPolicy.Result r = CookingPolicy.decide(CookingRequestMode.AUTO, 15, p50, p50 + 10);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
        assertThat(r.decision()).isEqualTo(decision);
    }

    @ParameterizedTest(name = "기본 P50={0} → {1}분")
    @DisplayName("기본 모드: P50 반올림, 5~60분, 점주가 직접")
    @CsvSource({"17.5, 20", "17.4, 15", "1, 5", "80, 60"})
    void normal(double p50, int minutes) {
        CookingPolicy.Result r = CookingPolicy.decide(CookingRequestMode.NORMAL, 0, p50, p50 + 5);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
        assertThat(r.decision()).isEqualTo(CookingDecision.MANUAL);
    }
}
