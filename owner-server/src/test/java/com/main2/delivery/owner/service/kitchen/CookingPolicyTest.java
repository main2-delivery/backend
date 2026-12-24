package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingRequestMode;

// 모드 3개 판정 경계값 (DUDU-118·119)
class CookingPolicyTest {

    @ParameterizedTest(name = "바쁨 P50={0} 조리중={1} → {2}분 {3}")
    @DisplayName("바쁨 모드: 자동 접수와 같은 P50 시간, 조리 중 10건 미만·60분 이하만 자동 접수, 나머지는 주문 폭주(자동 거절)")
    @CsvSource({
            "17.5,  0, 20, AUTO_ELIGIBLE",
            "62.4,  9, 60, AUTO_ELIGIBLE",
            "62.5,  0, 60, RESTRICTED",
            "20,   10, 20, RESTRICTED",
            "1,     0,  5, AUTO_ELIGIBLE"
    })
    void busy(double p50, int cooking, int minutes, CookingDecision decision) {
        CookingPolicy.Result r = CookingPolicy.decide(CookingRequestMode.BUSY, cooking, p50);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
        assertThat(r.decision()).isEqualTo(decision);
    }

    @ParameterizedTest(name = "자동 접수 P50={0} 조리중={1} → {2}분 {3}")
    @DisplayName("자동 접수 모드: 조리 중 10건 미만·60분 이하면 자동 접수, 나머지는 점주가 선택(REVIEW)")
    @CsvSource({
            "17.5,  0, 20, AUTO_ELIGIBLE",
            "62.4,  9, 60, AUTO_ELIGIBLE",
            "62.5,  0, 60, REVIEW",
            "20,   10, 20, REVIEW",
            "90,    0, 60, REVIEW"
    })
    void auto(double p50, int cooking, int minutes, CookingDecision decision) {
        CookingPolicy.Result r = CookingPolicy.decide(CookingRequestMode.AUTO, cooking, p50);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
        assertThat(r.decision()).isEqualTo(decision);
    }

    @ParameterizedTest(name = "같은 P50={0} 조리중={1} → 두 모드 모두 {2}분")
    @DisplayName("추천 시간은 자동 접수·바쁨 모드가 같다")
    @CsvSource({"25.6, 8, 25", "39.6, 12, 40"})
    void sameMinutes(double p50, int cooking, int minutes) {
        assertThat(CookingPolicy.decide(CookingRequestMode.AUTO, cooking, p50).displayMinutes()).isEqualTo(minutes);
        assertThat(CookingPolicy.decide(CookingRequestMode.BUSY, cooking, p50).displayMinutes()).isEqualTo(minutes);
    }

    @ParameterizedTest(name = "기본 P50={0} → {1}분")
    @DisplayName("기본 모드: P50 반올림, 5~60분, 점주가 직접")
    @CsvSource({"17.5, 20", "17.4, 15", "1, 5", "80, 60"})
    void normal(double p50, int minutes) {
        CookingPolicy.Result r = CookingPolicy.decide(CookingRequestMode.NORMAL, 0, p50);
        assertThat(r.displayMinutes()).isEqualTo(minutes);
        assertThat(r.decision()).isEqualTo(CookingDecision.MANUAL);
    }
}
