package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.core.entity.CookingModelStatus;
import com.main2.delivery.core.entity.CookingStoreModelEntity;
import com.main2.delivery.owner.client.StoreCookingModelClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository.Sample;
import com.main2.delivery.owner.repository.kitchen.CookingStoreModelRepository;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoreCookingLearningServiceTest {

    @Mock CookingSampleRepository samples;
    @Mock CookingStoreModelRepository models;
    @Mock StoreCookingModelWriter writer;
    @Mock StoreCookingModelClient client;

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 26, 12, 0);

    private StoreCookingLearningService service() {
        return new StoreCookingLearningService(samples, models, writer, client, JsonMapper.builder().build());
    }

    // 최신순 n건 (DB 와 같은 순서), i 번째 완료 시각 = T + (n - i)분
    private List<Sample> recent(int n) {
        List<Sample> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int minute = n - i;
            list.add(new Sample() {
                public String getFeatures() { return "{\"cooking_order_count\":" + minute + "}"; }
                public Number getMinutes() { return 10.0 + minute; }
                public Object getCookedAt() { return T.plusMinutes(minute); }
            });
        }
        return list;
    }

    private void pending(long count) {
        given(samples.countStoreSamples(eq(3L), any(), anyDouble(), anyDouble())).willReturn(count);
    }

    private StoreCookingModelClient.TrainResult result(boolean promoted) {
        return new StoreCookingModelClient.TrainResult("store-demo-3-1", "original", promoted,
                new StoreCookingModelClient.Scores(6.2, 2.0, 0.5), new StoreCookingModelClient.Scores(3.5, 1.2, 0.7), 0.04);
    }

    @Test
    @DisplayName("0건·29건 → 학습 안 함 (ml-python 호출 X)")
    void notYet() {
        for (long n : new long[] {0, 29}) {
            pending(n);
            assertThat(service().retrainIfDue(3L, CookingDataSource.DEMO)).isEmpty();
        }
        verify(client, never()).train(any(), any(), anyList(), anyList());
    }

    @Test
    @DisplayName("30건·31건 → 최근 30건을 오래된 순으로 앞 21건 학습·뒤 9건 검증, 결과 기록")
    @SuppressWarnings("unchecked")
    void trainsRecent30() {
        for (long n : new long[] {30, 31}) {
            pending(n);
            given(samples.storeSamples(eq(3L), any(), anyDouble(), anyDouble(), eq(30))).willReturn(recent(30));
            given(client.train(eq(3L), eq("demo"), anyList(), anyList())).willReturn(result(true));
            given(writer.record(any())).willAnswer(a -> a.getArgument(0));

            CookingStoreModelEntity saved = service().retrainIfDue(3L, CookingDataSource.DEMO).orElseThrow();

            ArgumentCaptor<List<Map<String, Object>>> train = ArgumentCaptor.forClass(List.class);
            ArgumentCaptor<List<Map<String, Object>>> gate = ArgumentCaptor.forClass(List.class);
            verify(client, org.mockito.Mockito.atLeastOnce()).train(eq(3L), eq("demo"), train.capture(), gate.capture());
            assertThat(train.getValue()).hasSize(21);
            assertThat(gate.getValue()).hasSize(9);
            // 시간순으로 분리하고 실제 조리시간을 정답으로 사용한다.
            assertThat(train.getValue().get(20).get("actual_minutes")).isEqualTo(31.0);
            assertThat(gate.getValue().get(0).get("actual_minutes")).isEqualTo(32.0);
            assertThat(((Map<?, ?>) train.getValue().get(0).get("features")).get("cooking_order_count")).isEqualTo(1);
            assertThat(gate.getValue().get(8).get("actual_minutes")).isEqualTo(40.0);
            assertThat(saved.getStatus()).isEqualTo(CookingModelStatus.ACTIVE);
            assertThat(saved.getStoreId()).isEqualTo(3L);
            assertThat(saved.getTrainedUntil()).isEqualTo(T.plusMinutes(30));   // 다음 학습은 이 뒤부터 → 중복 학습 X
            assertThat(saved.getOldMae()).isEqualTo(6.2);
        }
    }

    @Test
    @DisplayName("후보가 기준 미달 → REJECTED 로 기록 (기존 모델 유지)")
    void rejected() {
        pending(30);
        given(samples.storeSamples(eq(3L), any(), anyDouble(), anyDouble(), eq(30))).willReturn(recent(30));
        given(client.train(eq(3L), eq("real"), anyList(), anyList())).willReturn(result(false));
        given(writer.record(any())).willAnswer(a -> a.getArgument(0));

        assertThat(service().retrainIfDue(3L, CookingDataSource.REAL).orElseThrow().getStatus())
                .isEqualTo(CookingModelStatus.REJECTED);
    }

    @Test
    @DisplayName("관리자 실행: 30건 미만이면 400")
    void manualNotEnough() {
        given(samples.storeSamples(eq(3L), any(), anyDouble(), anyDouble(), anyInt())).willReturn(recent(12));
        assertThatThrownBy(() -> service().retrainNow(3L, CookingDataSource.DEMO))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(OwnerErrorCode.COOKING_STORE_RETRAIN_NOT_ENOUGH);
    }

    @Test
    @DisplayName("같은 매장 학습 중에 관리자 실행 → 409, 자동은 건너뜀")
    void running() throws Exception {
        pending(30);
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        given(samples.storeSamples(eq(3L), any(), anyDouble(), anyDouble(), eq(30))).willReturn(recent(30));
        given(client.train(eq(3L), eq("demo"), anyList(), anyList())).willAnswer(a -> {
            inside.countDown();
            release.await(5, TimeUnit.SECONDS);
            return result(true);
        });
        given(writer.record(any())).willAnswer(a -> a.getArgument(0));
        StoreCookingLearningService service = service();
        Thread first = new Thread(() -> service.retrainIfDue(3L, CookingDataSource.DEMO));
        first.start();
        assertThat(inside.await(5, TimeUnit.SECONDS)).isTrue();

        var state = service.state(3L, CookingDataSource.DEMO);
        assertThat(state.training()).isTrue();
        assertThat(state.learned()).isFalse();
        assertThat(com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto.StoreLearning.of(state).training()).isTrue();
        assertThat(service.state(3L, CookingDataSource.REAL).training()).isFalse();
        assertThat(service.state(4L, CookingDataSource.DEMO).training()).isFalse();
        assertThatThrownBy(() -> service.retrainNow(3L, CookingDataSource.DEMO))
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(OwnerErrorCode.COOKING_RETRAIN_RUNNING);
        assertThat(service.retrainIfDue(3L, CookingDataSource.DEMO)).isEmpty();
        release.countDown();
        first.join();
        assertThat(service.state(3L, CookingDataSource.DEMO).training()).isFalse();
    }

    @Test
    @DisplayName("예측: 적용 기록이 없으면 ml-python 을 부르지 않고, 버전이 다르면 매장 예측으로 쓰지 않음")
    void predict() {
        given(models.active(3L, CookingDataSource.DEMO)).willReturn(Optional.empty());
        assertThat(service().predict(3L, "demo", Map.of())).isEmpty();
        verify(client, never()).predict(any(), any(), any());

        CookingStoreModelEntity active = CookingStoreModelEntity.of(3L, "store-demo-3-1", CookingDataSource.DEMO, "original",
                true, 21, 9, T, new CookingModelEntity.Scores(6, 2, .5), new CookingModelEntity.Scores(3, 1, .7), 0.1, T);
        given(models.active(3L, CookingDataSource.DEMO)).willReturn(Optional.of(active));
        given(client.predict(3L, "demo", Map.of())).willReturn(Optional.of(new StoreCookingModelClient.Prediction("other", 20.0, 25.0)));
        assertThat(service().predict(3L, "demo", Map.of())).isEmpty();

        given(client.predict(3L, "demo", Map.of())).willReturn(
                Optional.of(new StoreCookingModelClient.Prediction("store-demo-3-1", 20.0, 25.0)));
        assertThat(service().predict(3L, "demo", Map.of())).isPresent();
        // 실제 모델 요청은 시연 기록을 보지 않음
        assertThat(service().predict(3L, "real", Map.of())).isEmpty();
    }
}
