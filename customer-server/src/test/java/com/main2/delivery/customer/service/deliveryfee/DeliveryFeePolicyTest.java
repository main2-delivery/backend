package com.main2.delivery.customer.service.deliveryfee;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 스프링 없이 계산식만 검증 (기본 배달팁 3,000원, k=0.25, 0.8~1.5배)
class DeliveryFeePolicyTest {

    private final DeliveryFeePolicy policy = new DeliveryFeePolicy(0.25, 0.8, 1.5);

    @Test
    @DisplayName("수요와 공급이 같으면 기본 배달팁")
    void sameDemandAndSupply() {
        DeliveryFeeQuote quote = policy.calculate(3000, 3, 3);
        assertThat(quote.fee()).isEqualTo(3000);
        assertThat(quote.level()).isEqualTo(SurgeLevel.NORMAL);
    }

    @Test
    @DisplayName("주문이 로봇의 3배면 1.5배 (상한 도달)")
    void surgeToMax() {
        DeliveryFeeQuote quote = policy.calculate(3000, 6, 2);
        assertThat(quote.fee()).isEqualTo(4500);
        assertThat(quote.level()).isEqualTo(SurgeLevel.SURGE);
    }

    @Test
    @DisplayName("주문이 아무리 몰려도 상한 1.5배를 넘지 않음")
    void neverAboveMax() {
        assertThat(policy.calculate(3000, 100, 1).fee()).isEqualTo(4500);
    }

    @Test
    @DisplayName("주문이 없고 로봇이 넉넉해도 하한 0.8배 아래로 안 내려감")
    void neverBelowMin() {
        DeliveryFeeQuote quote = policy.calculate(3000, 0, 5);
        assertThat(quote.fee()).isEqualTo(2400);
        assertThat(quote.level()).isEqualTo(SurgeLevel.DISCOUNT);
    }

    @Test
    @DisplayName("근처 대기 로봇이 0대면 상한 배율 + NO_ROBOT")
    void noRobot() {
        DeliveryFeeQuote quote = policy.calculate(3000, 2, 0);
        assertThat(quote.fee()).isEqualTo(4500);
        assertThat(quote.level()).isEqualTo(SurgeLevel.NO_ROBOT);
    }

    @Test
    @DisplayName("100원 단위로 반올림 (3,375원 → 3,400원)")
    void roundTo100() {
        // 수요 3 ÷ 공급 2 = 1.5 → 배율 1.125 → 3,375원
        assertThat(policy.calculate(3000, 3, 2).fee()).isEqualTo(3400);
    }

    @Test
    @DisplayName("기본 배달팁 0원(무료배달)은 그대로 0원")
    void freeDelivery() {
        DeliveryFeeQuote quote = policy.calculate(0, 10, 0);
        assertThat(quote.fee()).isZero();
        assertThat(quote.level()).isEqualTo(SurgeLevel.NORMAL);
    }
}