package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.repository.kitchen.CookingPredictionRepository;

@ExtendWith(MockitoExtension.class)
class AutoActionRecoveryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 23, 12, 0, 0);

    @Mock CookingPredictionRepository predictions;
    @Mock NewOrderCookingFlow flow;

    private AutoActionRecovery recovery() {
        return new AutoActionRecovery(predictions, new AutoAction(Duration.ofSeconds(5), Duration.ofSeconds(10)), flow,
                Duration.ofMinutes(3));
    }

    private static CookingPredictionEntity predicted(Long orderId, CookingRequestMode mode, CookingDecision decision,
            int minutes, LocalDateTime at) {
        return CookingPredictionEntity.predicted(orderId, 20L, mode, CookingPredictionSource.MODEL, "original",
                15.0, 18.0, minutes, decision, Map.of(), at);
    }

    private static Instant instant(LocalDateTime t) {
        return t.atZone(ZoneId.systemDefault()).toInstant();
    }

    @Test
    @DisplayName("예정 시각 전이면 원래 시각에 다시 예약")
    void beforeDue() {
        LocalDateTime predictedAt = NOW.minusSeconds(2);   // 자동 접수 예정 = +5초 → 3초 남음
        given(predictions.waiting(OrderStatus.PENDING)).willReturn(List.of(
                predicted(10L, CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE, 20, predictedAt)));

        AutoActionRecovery.Result r = recovery().recover(NOW);

        verify(flow).schedule(10L, 20L, AutoAction.Kind.ACCEPT, instant(predictedAt.plusSeconds(5)));
        assertThat(r).isEqualTo(new AutoActionRecovery.Result(1, 0, 0));
    }

    @Test
    @DisplayName("예정 시각이 지났지만 3분 이내면 바로 실행 예약 (바쁨 모드 자동 거절)")
    void withinLimit() {
        LocalDateTime predictedAt = NOW.minusMinutes(2);
        given(predictions.waiting(OrderStatus.PENDING)).willReturn(List.of(
                predicted(10L, CookingRequestMode.BUSY, CookingDecision.RESTRICTED, 70, predictedAt)));

        AutoActionRecovery.Result r = recovery().recover(NOW);

        verify(flow).schedule(10L, 20L, AutoAction.Kind.REJECT, instant(NOW));
        assertThat(r).isEqualTo(new AutoActionRecovery.Result(0, 1, 0));
    }

    @Test
    @DisplayName("예정 시각에서 3분 넘게 지났으면 자동 처리하지 않고 점주에게 넘김")
    void tooLate() {
        LocalDateTime predictedAt = NOW.minusMinutes(10);
        given(predictions.waiting(OrderStatus.PENDING)).willReturn(List.of(
                predicted(10L, CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE, 20, predictedAt)));

        AutoActionRecovery.Result r = recovery().recover(NOW);

        verify(flow).handOver(10L, 20L);
        verify(flow, never()).schedule(anyLong(), anyLong(), any(), any());
        assertThat(r).isEqualTo(new AutoActionRecovery.Result(0, 0, 1));
    }

    @Test
    @DisplayName("자동 처리 대상이 아니면(기본 모드·60분 초과·멈춤) 아무것도 안 함")
    void notTarget() {
        CookingPredictionEntity held = predicted(12L, CookingRequestMode.BUSY, CookingDecision.AUTO_ELIGIBLE, 20, NOW);
        held.holdAuto(NOW);
        given(predictions.waiting(OrderStatus.PENDING)).willReturn(List.of(
                predicted(10L, CookingRequestMode.NORMAL, CookingDecision.MANUAL, 15, NOW),
                predicted(11L, CookingRequestMode.AUTO, CookingDecision.REVIEW, 70, NOW),
                held));

        AutoActionRecovery.Result r = recovery().recover(NOW);

        verify(flow, never()).schedule(anyLong(), anyLong(), any(), any());
        verify(flow, never()).handOver(anyLong(), anyLong());
        assertThat(r).isEqualTo(new AutoActionRecovery.Result(0, 0, 0));
    }

    @Test
    @DisplayName("한 건이 실패해도 다음 주문은 계속 복구")
    void continueOnFailure() {
        given(predictions.waiting(OrderStatus.PENDING)).willReturn(List.of(
                predicted(10L, CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE, 20, NOW.minusMinutes(10)),
                predicted(11L, CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE, 20, NOW)));
        willThrow(new IllegalStateException("db")).given(flow).handOver(10L, 20L);

        AutoActionRecovery.Result r = recovery().recover(NOW);

        verify(flow).schedule(eq(11L), eq(20L), eq(AutoAction.Kind.ACCEPT), any(Instant.class));
        assertThat(r).isEqualTo(new AutoActionRecovery.Result(1, 0, 0));
    }
}
