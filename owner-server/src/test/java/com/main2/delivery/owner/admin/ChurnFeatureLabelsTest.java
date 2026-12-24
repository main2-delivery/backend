package com.main2.delivery.owner.admin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// 이탈 이유 문구 (DUDU-130): 특징 이름 + 그 고객의 값 → 관리자 화면 문장
class ChurnFeatureLabelsTest {

    @Test
    void 날_수는_반올림해서_일로() {
        assertThat(ChurnFeatureLabels.describe("days_since_last_order", 41.6)).isEqualTo("마지막 주문 후 42일");
    }

    @Test
    void 주문은_건_활동한_날은_일_나머지는_회() {
        assertThat(ChurnFeatureLabels.describe("orders_recent14", 0L)).isEqualTo("최근 14일 주문 0건");
        assertThat(ChurnFeatureLabels.describe("active_days", 5L)).isEqualTo("활동한 날 5일");
        assertThat(ChurnFeatureLabels.describe("payment_fail", 2L)).isEqualTo("결제 실패 2회");
    }

    @Test
    void 모르는_이름은_그대로() {
        assertThat(ChurnFeatureLabels.label("new_feature")).isEqualTo("new_feature");
    }
}
