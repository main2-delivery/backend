package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.main2.delivery.core.entity.CookingAcceptKind;
import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;

class AutoActionTest {

    private final AutoAction autoAction = new AutoAction(Duration.ofSeconds(5), Duration.ofSeconds(10));

    private static CookingPredictionEntity p(CookingRequestMode mode, CookingDecision decision) {
        return NewOrderCookingFlowTest.prediction(10L, mode, decision, 30);
    }

    @Test
    @DisplayName("자동 접수·바쁨 + AUTO_ELIGIBLE → 5초 뒤 접수, 바쁨 + RESTRICTED → 10초 뒤 거절")
    void plan() {
        CookingPredictionEntity auto = p(CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE);
        AutoAction.Plan accept = autoAction.plan(auto);
        assertThat(accept.kind()).isEqualTo(AutoAction.Kind.ACCEPT);
        assertThat(accept.at()).isEqualTo(auto.getPredictedAt().plusSeconds(5));
        assertThat(accept.minutes()).isEqualTo(30);

        assertThat(autoAction.plan(p(CookingRequestMode.BUSY, CookingDecision.AUTO_ELIGIBLE)).kind()).isEqualTo(AutoAction.Kind.ACCEPT);

        CookingPredictionEntity rush = p(CookingRequestMode.BUSY, CookingDecision.RESTRICTED);
        AutoAction.Plan reject = autoAction.plan(rush);
        assertThat(reject.kind()).isEqualTo(AutoAction.Kind.REJECT);
        assertThat(reject.at()).isEqualTo(rush.getPredictedAt().plusSeconds(10));
    }

    @Test
    @DisplayName("자동 접수 모드 60분 초과(REVIEW)·기본 모드·이미 접수·점주가 멈춤·예측 없음 → 예약 없음")
    void noPlan() {
        assertThat(autoAction.plan(p(CookingRequestMode.AUTO, CookingDecision.REVIEW))).isNull();
        assertThat(autoAction.plan(p(CookingRequestMode.NORMAL, CookingDecision.MANUAL))).isNull();
        assertThat(autoAction.plan(null)).isNull();

        CookingPredictionEntity accepted = p(CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE);
        accepted.accept(CookingAcceptKind.MANUAL, 30, 1, LocalDateTime.now());
        assertThat(autoAction.plan(accepted)).isNull();

        CookingPredictionEntity held = p(CookingRequestMode.BUSY, CookingDecision.RESTRICTED);
        held.holdAuto(LocalDateTime.now());
        assertThat(autoAction.plan(held)).isNull();
    }

    @Test
    @DisplayName("주문서에는 접수 대기(PENDING)일 때만 autoAction·autoActionAt 을 싣는다")
    void onlyPending() {
        CookingPredictionEntity rush = p(CookingRequestMode.BUSY, CookingDecision.RESTRICTED);
        AutoAction.Plan plan = autoAction.plan(rush);

        OwnerOrderResponseDto pending = OwnerOrderResponseDto.builder().status("PENDING").build().withPrediction(rush, plan);
        assertThat(pending.getAutoAction()).isEqualTo("REJECT");
        assertThat(pending.getAutoActionAt()).isEqualTo(plan.at());

        OwnerOrderResponseDto rejected = OwnerOrderResponseDto.builder().status("REJECTED").build().withPrediction(rush, plan);
        assertThat(rejected.getAutoAction()).isNull();
        assertThat(rejected.getAutoActionAt()).isNull();
    }
}
