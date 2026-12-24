package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionSource;
import com.main2.delivery.core.entity.CookingRequestMode;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.client.CookingMlClient;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingFeatures;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingInput;

@ExtendWith(MockitoExtension.class)
class CookingPredictionServiceTest {

    @Mock CookingFeatureCalculator featureCalculator;
    @Mock CookingMlClient mlClient;
    @Mock CookingRecordWriter recordWriter;
    @Mock SimulationSpeed simulationSpeed;
    @InjectMocks CookingPredictionService service;

    private static final Map<String, Object> FEATURES = Map.of("category_id", 1);

    private void pending(int cookingCount, double median, double p75) {
        given(featureCalculator.load(10L)).willReturn(Optional.of(new CookingInput(10L, 20L, OrderStatus.PENDING,
                new CookingFeatures(FEATURES, cookingCount, median, p75, true))));
    }

    @Test
    @DisplayName("ml-python 응답이 있으면 MODEL 로 저장하고 판정은 서버 규칙으로 (배속 20 → demo)")
    void model() {
        pending(0, 15, 18);
        given(recordWriter.mode(20L)).willReturn(KitchenMode.BUSY);
        given(simulationSpeed.speed()).willReturn(20.0);
        given(mlClient.predict(10L, 20L, "busy", "demo", FEATURES))
                .willReturn(Optional.of(new CookingMlClient.Prediction("original", 15.4, 18.3, 20, "auto_eligible")));

        service.predict(10L);

        verify(recordWriter).savePrediction(eq(10L), eq(20L), eq(CookingRequestMode.BUSY), eq(CookingPredictionSource.MODEL),
                eq("original"), eq(15.4), eq(18.3), eq(15), eq(CookingDecision.AUTO_ELIGIBLE), eq(FEATURES), any());
    }

    @Test
    @DisplayName("자동 접수 모드는 ml-python 에 normal(P50)로 묻고, 60분 넘으면 REVIEW(점주가 직접)")
    void autoMode() {
        pending(3, 15, 18);
        given(recordWriter.mode(20L)).willReturn(KitchenMode.AUTO);
        given(simulationSpeed.speed()).willReturn(1.0);
        given(mlClient.predict(10L, 20L, "normal", "real", FEATURES))
                .willReturn(Optional.of(new CookingMlClient.Prediction("original", 63.0, 70.0, 60, "manual")));

        service.predict(10L);

        verify(recordWriter).savePrediction(eq(10L), eq(20L), eq(CookingRequestMode.AUTO), eq(CookingPredictionSource.MODEL),
                eq("original"), eq(63.0), eq(70.0), eq(60), eq(CookingDecision.REVIEW), eq(FEATURES), any());
    }

    @Test
    @DisplayName("조리 중이 학습 범위(8건)를 넘으면 넘는 1건마다 P50 +3.5분, P75 +4분: 12건 → 25.6+14 = 39.6 → 40분 (자동 접수 모드 10건 이상 → 점주 선택)")
    void beyondTraining() {
        pending(12, 15, 18);
        given(recordWriter.mode(20L)).willReturn(KitchenMode.AUTO);
        given(simulationSpeed.speed()).willReturn(1.0);
        given(mlClient.predict(10L, 20L, "normal", "real", FEATURES))
                .willReturn(Optional.of(new CookingMlClient.Prediction("original", 25.6, 31.3, 25, "manual")));

        service.predict(10L);

        verify(recordWriter).savePrediction(eq(10L), eq(20L), eq(CookingRequestMode.AUTO), eq(CookingPredictionSource.MODEL),
                eq("original"), eq(39.6), eq(47.3), eq(40), eq(CookingDecision.REVIEW), eq(FEATURES), any());
    }

    @Test
    @DisplayName("조리 중 8건 이하는 모델 값 그대로")
    void withinTraining() {
        double[] v = CookingPredictionService.beyondTraining(8, 25.6, 31.3);
        org.assertj.core.api.Assertions.assertThat(v).containsExactly(25.6, 31.3);
    }

    @Test
    @DisplayName("통계 대체도 밀린 주문을 반영: 조리 중 4건이면 P50 +14분, P75 +16분 → 바쁨 모드도 P50 31.5 → 30분")
    void statsBacklog() {
        pending(4, 17.5, 22);
        given(recordWriter.mode(20L)).willReturn(KitchenMode.BUSY);
        given(simulationSpeed.speed()).willReturn(1.0);
        given(mlClient.predict(anyLong(), anyLong(), anyString(), anyString(), anyMap())).willReturn(Optional.empty());

        service.predict(10L);

        verify(recordWriter).savePrediction(eq(10L), eq(20L), eq(CookingRequestMode.BUSY), eq(CookingPredictionSource.STATS),
                isNull(), eq(31.5), eq(38.0), eq(30), eq(CookingDecision.AUTO_ELIGIBLE), eq(FEATURES), any());
    }

    @Test
    @DisplayName("ml-python 이 실패하면 가게 통계(STATS)로 같은 규칙 판정: 일반 모드 중앙값 17.5 → 20분")
    void stats() {
        pending(0, 17.5, 22);
        given(recordWriter.mode(20L)).willReturn(KitchenMode.MANUAL);
        given(simulationSpeed.speed()).willReturn(1.0);
        given(mlClient.predict(anyLong(), anyLong(), anyString(), eq("real"), anyMap())).willReturn(Optional.empty());

        service.predict(10L);

        verify(recordWriter).savePrediction(eq(10L), eq(20L), eq(CookingRequestMode.NORMAL), eq(CookingPredictionSource.STATS),
                isNull(), eq(17.5), eq(22.0), eq(20), eq(CookingDecision.MANUAL), eq(FEATURES), any());
    }

    @Test
    @DisplayName("이미 접수된 주문·카테고리 없는 가게는 예측하지 않는다")
    void skip() {
        given(featureCalculator.load(10L)).willReturn(Optional.of(new CookingInput(10L, 20L, OrderStatus.ACCEPTED, null)));
        given(featureCalculator.load(11L)).willReturn(Optional.of(new CookingInput(11L, 20L, OrderStatus.PENDING, null)));

        assertThat(service.predict(10L)).isEmpty();
        assertThat(service.predict(11L)).isEmpty();
        verify(mlClient, never()).predict(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("예측 중 예외가 나도 밖으로 던지지 않는다 (새 주문 흐름을 막지 않음)")
    void neverThrows() {
        given(featureCalculator.load(10L)).willThrow(new IllegalStateException("DB 끊김"));
        assertThat(service.predict(10L)).isEmpty();
        verify(recordWriter, never()).savePrediction(any(), any(), any(), any(), any(), any(), any(), anyInt(), any(), any(), any());
    }
}
