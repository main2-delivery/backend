package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.client.CookingMlClient;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreRepository;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingFeatures;

// 관리자 [시연 데이터로 재학습] 가짜 완료 주문 (DUDU-116)
@ExtendWith(MockitoExtension.class)
class CookingDemoRetrainServiceTest {

    @Mock StoreRepository stores;
    @Mock CookingFeatureCalculator calculator;
    @Mock CookingMlClient ml;
    @Mock CookingRetrainService retrain;
    CookingDemoRetrainService service;

    @BeforeEach
    void setUp() {
        service = new CookingDemoRetrainService(stores, calculator, ml, retrain, seed -> new Random(7));
    }

    private void oneStore() {
        oneStore(Optional.of(new CookingMlClient.Prediction("original", 20.0, 25.0, 20, "MANUAL")));
    }

    private void oneStore(Optional<CookingMlClient.Prediction> prediction) {
        StoreEntity store = mock(StoreEntity.class);
        given(store.getId()).willReturn(20L);
        given(stores.owned()).willReturn(List.of(store));
        given(calculator.simulate(eq(store), anyInt(), any())).willReturn(Optional.of(new CookingFeatures(
                Map.of("category_id", 3, "cooking_order_count", 0, "menu_count", 2), 0, 18, 23, true)));
        given(ml.predict(anyLong(), eq(20L), eq("normal"), eq("demo"), anyMap()))
                .willReturn(prediction);
    }

    @Test
    @DisplayName("30건: 조리 중 0~8건(학습 범위), 정답 = 시연 예측 + 가게 차이 + 잡음 → 평균이 예측 + 차이 근처")
    void samples() {
        oneStore();

        List<Map<String, Object>> rows = service.samples(6, new Random(7));

        assertThat(rows).hasSize(CookingDemoRetrainService.COUNT);
        double mean = 0;
        for (Map<String, Object> row : rows) {
            @SuppressWarnings("unchecked")
            Map<String, Object> f = (Map<String, Object>) row.get("features");
            assertThat((int) f.get("cooking_order_count")).isBetween(0, 8);
            assertThat((int) f.get("pending_order_count")).isBetween(0, 3);
            assertThat(f).containsEntry("category_id", 3);
            mean += (double) row.get("actual_minutes") / rows.size();
        }
        assertThat(mean).isBetween(26 - 3.0, 26 + 3.0);
    }

    @Test
    @DisplayName("재학습은 시연(DEMO)으로만, 가게 차이가 범위 밖이면 400")
    void demoOnly() {
        oneStore();

        service.retrain(6);

        verify(retrain).retrainWith(eq(CookingDataSource.DEMO), any(), any());
        for (double bad : new double[] {-11, 16, Double.NaN}) {
            assertThatThrownBy(() -> service.retrain(bad))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(OwnerErrorCode.COOKING_DEMO_INVALID_SHIFT);
        }
        verify(retrain, never()).retrainWith(eq(CookingDataSource.REAL), any(), any());
    }

    @Test
    @DisplayName("예측 서버가 안 되면 재학습하지 않음")
    void mlDown() {
        oneStore(Optional.empty());

        assertThatThrownBy(() -> service.retrain(6))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(OwnerErrorCode.COOKING_RETRAIN_FAILED);
        verify(retrain, never()).retrainWith(any(), any(), any());
    }
}
