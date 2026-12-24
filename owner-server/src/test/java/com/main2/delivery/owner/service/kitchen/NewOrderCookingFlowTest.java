package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.TaskScheduler;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.service.order.OrderSseService;
import com.main2.delivery.owner.service.order.OwnerOrderService;

@ExtendWith(MockitoExtension.class)
class NewOrderCookingFlowTest {

    @Mock CookingPredictionService predictionService;
    @Mock CookingRecordWriter recordWriter;
    @Mock CookingFeatureCalculator featureCalculator;
    @Mock OwnerOrderService ownerOrderService;
    @Mock OrderSseService orderSseService;
    @Mock TaskScheduler taskScheduler;

    private NewOrderCookingFlow flow() {
        return new NewOrderCookingFlow(predictionService, recordWriter, featureCalculator, ownerOrderService, orderSseService, taskScheduler,
                new AutoAction(Duration.ofSeconds(5), Duration.ofSeconds(10)));
    }

    static CookingPredictionEntity prediction(Long orderId, CookingRequestMode mode, CookingDecision decision, int minutes) {
        return CookingPredictionEntity.predicted(orderId, 20L, mode, CookingPredictionSource.MODEL, "original",
                15.0, 18.0, minutes, decision, Map.of(), LocalDateTime.now());
    }

    private CookingPredictionEntity given(CookingRequestMode mode, CookingDecision decision) {
        CookingPredictionEntity p = prediction(10L, mode, decision, 20);
        org.mockito.BDDMockito.given(predictionService.predict(10L)).willReturn(Optional.of(p));
        return p;
    }

    // 예약된 작업을 꺼내 바로 실행
    private Instant runScheduled() {
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Instant> at = ArgumentCaptor.forClass(Instant.class);
        verify(taskScheduler).schedule(task.capture(), at.capture());
        task.getValue().run();
        return at.getValue();
    }

    @Test
    @DisplayName("자동 접수 모드 + AUTO_ELIGIBLE → 주문서를 먼저 보내고 5초 뒤 접수 예약, 실행 때 같은 모드면 접수")
    void autoAccept() {
        CookingPredictionEntity p = given(CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE);
        OwnerOrderResponseDto card = OwnerOrderResponseDto.builder().orderId(10L).build();
        org.mockito.BDDMockito.given(ownerOrderService.getOrderCard(10L)).willReturn(card);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.AUTO);
        org.mockito.BDDMockito.given(ownerOrderService.autoAccept(10L, 20)).willReturn(Optional.of(mock(OrderStatusResponseDto.class)));

        Instant before = Instant.now();
        assertThat(flow().handle(10L, 20L)).isTrue();
        verify(orderSseService).push(20L, "new-order", card);
        verify(ownerOrderService, never()).autoAccept(any(), anyInt());

        Instant at = runScheduled();
        assertThat(at).isBetween(before.plusSeconds(5), Instant.now().plusSeconds(5));
        verify(ownerOrderService).autoAccept(10L, 20);
    }

    @Test
    @DisplayName("바쁨 모드 + 주문 폭주(RESTRICTED) → 10초 뒤 자동 거절")
    void busyReject() {
        CookingPredictionEntity p = given(CookingRequestMode.BUSY, CookingDecision.RESTRICTED);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.BUSY);
        org.mockito.BDDMockito.given(ownerOrderService.autoReject(10L)).willReturn(Optional.of(mock(OrderStatusResponseDto.class)));

        Instant before = Instant.now();
        assertThat(flow().handle(10L, 20L)).isTrue();
        Instant at = runScheduled();

        assertThat(at).isBetween(before.plusSeconds(10), Instant.now().plusSeconds(10));
        verify(ownerOrderService).autoReject(10L);
        verify(ownerOrderService, never()).autoAccept(any(), anyInt());
    }

    @Test
    @DisplayName("바쁨 모드: 접수 대기 5초 사이 조리 중이 10건 차면 접수 대신 자동 거절")
    void busyFullBeforeAccept() {
        CookingPredictionEntity p = given(CookingRequestMode.BUSY, CookingDecision.AUTO_ELIGIBLE);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.BUSY);
        org.mockito.BDDMockito.given(featureCalculator.cookingNow(20L, 10L)).willReturn(10);

        flow().handle(10L, 20L);
        runScheduled();

        verify(ownerOrderService).autoReject(10L);
        verify(ownerOrderService, never()).autoAccept(any(), anyInt());
    }

    @Test
    @DisplayName("자동 접수 모드: 접수 대기 5초 사이 조리 중이 10건 차면 자동 접수하지 않고 점주에게 넘김")
    void autoFullBeforeAccept() {
        CookingPredictionEntity p = given(CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.AUTO);
        org.mockito.BDDMockito.given(featureCalculator.cookingNow(20L, 10L)).willReturn(12);

        flow().handle(10L, 20L);
        runScheduled();

        verify(recordWriter).holdAuto(eq(10L), any());
        verify(ownerOrderService, never()).autoAccept(any(), anyInt());
        verify(ownerOrderService, never()).autoReject(any());
    }

    @Test
    @DisplayName("실행 전에 모드를 바꿨으면 건너뛴다")
    void modeChanged() {
        CookingPredictionEntity p = given(CookingRequestMode.BUSY, CookingDecision.RESTRICTED);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.MANUAL);

        flow().handle(10L, 20L);
        runScheduled();

        verify(ownerOrderService, never()).autoReject(any());
    }

    @Test
    @DisplayName("점주가 팝업을 건드려 멈췄으면(auto-hold) 거절하지 않는다")
    void held() {
        CookingPredictionEntity p = given(CookingRequestMode.BUSY, CookingDecision.RESTRICTED);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.BUSY);

        flow().handle(10L, 20L);
        p.holdAuto(LocalDateTime.now());
        runScheduled();

        verify(ownerOrderService, never()).autoReject(any());
    }

    @Test
    @DisplayName("자동 접수 모드 60분 초과(REVIEW)·기본 모드·예측 없음은 예약하지 않는다")
    void noSchedule() {
        org.mockito.BDDMockito.given(predictionService.predict(10L)).willReturn(Optional.of(prediction(10L, CookingRequestMode.AUTO, CookingDecision.REVIEW, 60)));
        org.mockito.BDDMockito.given(predictionService.predict(11L)).willReturn(Optional.of(prediction(11L, CookingRequestMode.NORMAL, CookingDecision.MANUAL, 15)));
        org.mockito.BDDMockito.given(predictionService.predict(12L)).willReturn(Optional.empty());

        NewOrderCookingFlow flow = flow();
        assertThat(flow.handle(10L, 20L)).isFalse();
        assertThat(flow.handle(11L, 20L)).isFalse();
        assertThat(flow.handle(12L, 20L)).isFalse();
        verify(taskScheduler, never()).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @DisplayName("재시작 복구: 저장된 예측으로 정해진 시각에 다시 예약, 실행 때는 같은 확인을 거쳐 접수")
    void recoverSchedule() {
        CookingPredictionEntity p = prediction(10L, CookingRequestMode.AUTO, CookingDecision.AUTO_ELIGIBLE, 20);
        org.mockito.BDDMockito.given(recordWriter.prediction(10L)).willReturn(Optional.of(p));
        org.mockito.BDDMockito.given(recordWriter.mode(20L)).willReturn(KitchenMode.AUTO);
        org.mockito.BDDMockito.given(ownerOrderService.autoAccept(10L, 20)).willReturn(Optional.of(mock(OrderStatusResponseDto.class)));
        Instant when = Instant.now().plusSeconds(3);

        flow().schedule(10L, 20L, AutoAction.Kind.ACCEPT, when);

        assertThat(runScheduled()).isEqualTo(when);
        verify(ownerOrderService).autoAccept(10L, 20);
        verify(predictionService, never()).predict(any());
    }

    @Test
    @DisplayName("너무 늦은 예약은 멈춤으로 바꾸고 주문서를 다시 보낸다 (점주가 직접 처리)")
    void handOver() {
        OwnerOrderResponseDto card = OwnerOrderResponseDto.builder().orderId(10L).build();
        org.mockito.BDDMockito.given(ownerOrderService.getOrderCard(10L)).willReturn(card);

        flow().handOver(10L, 20L);

        verify(recordWriter).holdAuto(eq(10L), any(LocalDateTime.class));
        verify(orderSseService).push(20L, "new-order", card);
        verify(taskScheduler, never()).schedule(any(Runnable.class), any(Instant.class));
    }
}
