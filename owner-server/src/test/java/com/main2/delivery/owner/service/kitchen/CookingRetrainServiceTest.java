package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import tools.jackson.databind.json.JsonMapper;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.core.entity.CookingModelStatus;
import com.main2.delivery.owner.client.CookingRetrainClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.kitchen.CookingModelRepository;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository;
import com.main2.delivery.owner.repository.kitchen.CookingSampleRepository.Sample;

// 재학습 표본 고르기·나누기·기록 (DUDU-116 노트북 07, V30)
@ExtendWith(MockitoExtension.class)
class CookingRetrainServiceTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 23, 3, 0);

    @Mock CookingSampleRepository samples;
    @Mock CookingModelRepository models;
    @Mock CookingModelWriter writer;
    @Mock CookingRetrainClient client;

    CookingRetrainService service;

    @BeforeEach
    void setUp() {
        service = new CookingRetrainService(samples, models, writer, client, JsonMapper.builder().build(), 30);
    }

    private static List<Sample> rows(int n) {
        List<Sample> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int minute = i;
            list.add(new Sample() {
                public String getFeatures() { return "{\"category_id\": 6, \"menu_count\": 2, \"store_median_30\": 17.5}"; }
                public Number getMinutes() { return 20.0 + minute; }
                public Object getCookedAt() { return Timestamp.valueOf(T.plusMinutes(minute)); }
            });
        }
        return list;
    }

    private static CookingRetrainClient.Result result(boolean promoted) {
        return new CookingRetrainClient.Result("demo-2", "original", promoted,
                new CookingRetrainClient.Scores(8.0, 1.0, 0.5), new CookingRetrainClient.Scores(1.4, 0.6, 0.7), 0.3);
    }

    @Test
    @DisplayName("시간순 앞 70% 학습·뒤 30% 검증으로 보내고, 결과를 마지막 완료 시각과 함께 기록")
    @SuppressWarnings("unchecked")
    void splitAndRecord() {
        given(models.latest(eq(CookingDataSource.DEMO), any(Pageable.class))).willReturn(List.of());
        given(samples.samples(any(), eq(1.0001), eq(60.0), anyInt())).willReturn(rows(40));
        given(client.retrain(eq("demo"), any(), any())).willReturn(result(true));
        given(writer.record(any())).willAnswer(a -> a.getArgument(0));

        CookingModelEntity saved = service.retrainNow(CookingDataSource.DEMO);

        ArgumentCaptor<List<Map<String, Object>>> train = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<Map<String, Object>>> gate = ArgumentCaptor.forClass(List.class);
        verify(client).retrain(eq("demo"), train.capture(), gate.capture());
        assertThat(train.getValue()).hasSize(28);
        assertThat(gate.getValue()).hasSize(12);
        assertThat(train.getValue().get(0)).containsEntry("actual_minutes", 20.0);
        assertThat((Map<String, Object>) train.getValue().get(0).get("features")).containsEntry("category_id", 6);
        assertThat(gate.getValue().get(0)).containsEntry("actual_minutes", 48.0);   // 검증은 뒤쪽(늦게 끝난) 주문

        assertThat(saved.getStatus()).isEqualTo(CookingModelStatus.ACTIVE);
        assertThat(saved.getTrainedUntil()).isEqualTo(T.plusMinutes(39));
        assertThat(saved.getTrainCount()).isEqualTo(28);
        assertThat(saved.getOldMae()).isEqualTo(8.0);
        assertThat(saved.getNewMae()).isEqualTo(1.4);
    }

    @Test
    @DisplayName("다음 표본은 마지막 재학습(탈락 포함)의 trained_until 이후, 실제는 배속 1만")
    void afterLatest() {
        CookingModelEntity rejected = CookingModelEntity.of("real-1", CookingDataSource.REAL, "original", false, 28, 12,
                T, new CookingModelEntity.Scores(1, 1, 0.75), new CookingModelEntity.Scores(1, 1, 0.75), 0.3, T);
        given(models.latest(eq(CookingDataSource.REAL), any(Pageable.class))).willReturn(List.of(rejected));
        given(samples.countSamples(T, 1, 1)).willReturn(29L);

        assertThat(service.pendingCount(CookingDataSource.REAL)).isEqualTo(29);
        assertThat(service.retrainIfDue(CookingDataSource.REAL)).isEmpty();   // 30건 미만 → 자동 재학습 안 함
        verify(client, never()).retrain(any(), any(), any());
    }

    @Test
    @DisplayName("자동: 30건 이상 쌓이면 재학습, 탈락이면 REJECTED 로 기록")
    void autoWhenDue() {
        given(models.latest(eq(CookingDataSource.DEMO), any(Pageable.class))).willReturn(List.of());
        given(samples.countSamples(any(), eq(1.0001), eq(60.0))).willReturn(30L);
        given(samples.samples(any(), eq(1.0001), eq(60.0), anyInt())).willReturn(rows(30));
        given(client.retrain(eq("demo"), any(), any())).willReturn(result(false));
        given(writer.record(any())).willAnswer(a -> a.getArgument(0));

        assertThat(service.retrainIfDue(CookingDataSource.DEMO)).get()
                .extracting(CookingModelEntity::getStatus).isEqualTo(CookingModelStatus.REJECTED);
    }

    @Test
    @DisplayName("관리자 재학습: 15건 미만이면 400")
    void notEnough() {
        given(models.latest(eq(CookingDataSource.DEMO), any(Pageable.class))).willReturn(List.of());
        given(samples.samples(any(), eq(1.0001), eq(60.0), anyInt())).willReturn(rows(14));

        assertThatThrownBy(() -> service.retrainNow(CookingDataSource.DEMO))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(OwnerErrorCode.COOKING_RETRAIN_NOT_ENOUGH);
        verify(writer, never()).record(any());
    }

    @Test
    @DisplayName("자동 기준은 최소 15건 (설정이 더 작아도)")
    void minimumFloor() {
        assertThat(new CookingRetrainService(samples, models, writer, client, JsonMapper.builder().build(), 5).autoMinimum()).isEqualTo(15);
        assertThat(CookingRetrainService.time(Timestamp.valueOf(T))).isEqualTo(T);
        assertThat(CookingRetrainService.time(T)).isEqualTo(T);
    }
}
