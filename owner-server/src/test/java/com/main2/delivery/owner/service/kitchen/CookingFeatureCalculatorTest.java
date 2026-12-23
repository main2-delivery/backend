package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CookingFeatureCalculatorTest {

    @Test
    @DisplayName("분위수는 numpy 기본(선형 보간)과 같다")
    void quantile() {
        List<Double> v = List.of(10.0, 20.0, 30.0, 40.0);
        assertThat(CookingFeatureCalculator.quantile(v, 0.5)).isEqualTo(25.0);
        assertThat(CookingFeatureCalculator.quantile(v, 0.75)).isEqualTo(32.5);
        assertThat(CookingFeatureCalculator.quantile(List.of(7.0), 0.75)).isEqualTo(7.0);
    }
}
