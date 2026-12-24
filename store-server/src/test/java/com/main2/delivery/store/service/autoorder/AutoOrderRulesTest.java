package com.main2.delivery.store.service.autoorder;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 자동 발주 숫자 규칙 (DUDU-42)
class AutoOrderRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    @Test
    @DisplayName("입고가 3번 미만이면 N = 마지막 입고(없으면 등록)부터 오늘까지")
    void horizon_sinceLastInbound() {
        assertThat(AutoOrderRules.horizonDays(List.of(TODAY.minusDays(9)), TODAY.minusDays(100), TODAY)).isEqualTo(9);
        assertThat(AutoOrderRules.horizonDays(List.of(), TODAY.minusDays(12), TODAY)).isEqualTo(12);
    }

    @Test
    @DisplayName("입고가 3번 이상이면 N = 입고 간격의 중앙값 (한 번 튄 간격에 흔들리지 않음)")
    void horizon_medianGap() {
        // 간격 7, 6, 20 → 중앙값 7
        List<LocalDate> inbounds = List.of(TODAY.minusDays(1), TODAY.minusDays(21), TODAY.minusDays(27), TODAY.minusDays(34));
        assertThat(AutoOrderRules.horizonDays(inbounds, TODAY.minusDays(200), TODAY)).isEqualTo(7);
    }

    @Test
    @DisplayName("N 은 3~30일로 자른다")
    void horizon_clamped() {
        assertThat(AutoOrderRules.horizonDays(List.of(TODAY), TODAY.minusDays(5), TODAY)).isEqualTo(3);
        assertThat(AutoOrderRules.horizonDays(List.of(), TODAY.minusDays(90), TODAY)).isEqualTo(30);
    }

    @Test
    @DisplayName("사용량은 등록일(최대 2년 전)부터 어제까지 하루 한 칸, 기록 없는 날은 0")
    void usageSeries_fillsZeros() {
        LocalDate start = AutoOrderRules.usageStart(TODAY.minusDays(3), TODAY);
        List<Double> s = AutoOrderRules.usageSeries(Map.of(TODAY.minusDays(2), 500L), start, TODAY);
        assertThat(start).isEqualTo(TODAY.minusDays(3));
        assertThat(s).containsExactly(0.0, 500.0, 0.0);
        assertThat(AutoOrderRules.usageStart(TODAY.minusDays(5000), TODAY)).isEqualTo(TODAY.minusDays(730));
    }
}
