package com.main2.delivery.owner.service.order;

import com.main2.delivery.owner.dto.order.OwnerSettlementEstimateDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// 예상 입금액 계산 (DUDU-87). 계산만 하는 부품이라 스프링·Mock 없이 new 로 만들어 확인
class SettlementEstimatorTest {

    // 12-11 팀 확정 값: 중개 6.8%, 결제 3.0%, 수수료 부가세 10%
    private final SettlementEstimator estimator = new SettlementEstimator(0.068, 0.03, 0.10);

    @Test
    @DisplayName("매출 120,000원이면 중개 8,160 · 결제 3,600 · 부가세 1,176 을 빼고 107,064원")
    void estimate() {
        OwnerSettlementEstimateDto result = estimator.estimate(120_000, 0);

        assertThat(result.getCommissionFee()).isEqualTo(8_160);
        assertThat(result.getPaymentFee()).isEqualTo(3_600);
        assertThat(result.getVat()).isEqualTo(1_176);
        assertThat(result.getExpectedPayout()).isEqualTo(107_064);
    }

    @Test
    @DisplayName("원 미만은 반올림: 12,345원이면 839 · 370 · 121 을 빼고 11,015원")
    void estimateRound() {
        OwnerSettlementEstimateDto result = estimator.estimate(12_345, 0);

        assertThat(result.getCommissionFee()).isEqualTo(839);   // 839.46
        assertThat(result.getPaymentFee()).isEqualTo(370);      // 370.35
        assertThat(result.getVat()).isEqualTo(121);             // 120.9
        assertThat(result.getExpectedPayout()).isEqualTo(11_015);
    }

    @Test
    @DisplayName("점주 부담 할인이 있으면 중개수수료는 할인 뺀 금액에만 붙고, 할인도 입금액에서 빠진다")
    void estimateWithOwnerDiscount() {
        OwnerSettlementEstimateDto result = estimator.estimate(100_000, 10_000);

        assertThat(result.getCommissionFee()).isEqualTo(6_120);   // (100,000 − 10,000) × 6.8%
        assertThat(result.getPaymentFee()).isEqualTo(3_000);      // 100,000 × 3%
        assertThat(result.getVat()).isEqualTo(912);               // (6,120 + 3,000) × 10%
        assertThat(result.getExpectedPayout()).isEqualTo(79_968); // 100,000 − 6,120 − 3,000 − 912 − 10,000
    }

    @Test
    @DisplayName("오늘 배달 완료가 없어 매출이 0이면 전부 0")
    void estimateZero() {
        OwnerSettlementEstimateDto result = estimator.estimate(0, 0);

        assertThat(result.getCommissionFee()).isZero();
        assertThat(result.getPaymentFee()).isZero();
        assertThat(result.getVat()).isZero();
        assertThat(result.getExpectedPayout()).isZero();
    }
}
