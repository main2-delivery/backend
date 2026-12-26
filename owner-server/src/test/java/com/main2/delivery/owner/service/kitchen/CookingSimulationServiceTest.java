package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.client.CookingMlClient;
import com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto;
import com.main2.delivery.owner.dto.kitchen.CookingSimulationResponseDto.Point;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreRepository;
import com.main2.delivery.owner.service.kitchen.CookingFeatureCalculator.CookingFeatures;

@ExtendWith(MockitoExtension.class)
class CookingSimulationServiceTest {

    @Mock StoreRepository storeRepository;
    @Mock CookingFeatureCalculator featureCalculator;
    @Mock CookingMlClient mlClient;
    @Mock SimulationSpeed simulationSpeed;
    @Mock StoreCookingLearningService storeLearning;

    private CookingSimulationService service() {
        return new CookingSimulationService(storeRepository, featureCalculator, mlClient, simulationSpeed, storeLearning);
    }

    private StoreEntity store() {
        StoreEntity store = mock(StoreEntity.class);
        given(store.getStoreName()).willReturn("띱 치킨");
        given(storeRepository.findById(20L)).willReturn(Optional.of(store));
        CookingFeatures base = new CookingFeatures(Map.of("category_id", 1, "cooking_order_count", 3), 3, 18.0, 22.0, true);
        given(featureCalculator.simulate(eq(store), eq(2), any())).willReturn(Optional.of(base));
        return store;
    }

    // 조리 중 1건마다 4분씩 늘어나는 가짜 ml-python 응답
    private void mlAnswers() {
        for (int c = 0; c <= CookingSimulationService.MAX_COOKING; c++) {
            Map<String, Object> f = Map.of("category_id", 1, "cooking_order_count", c);
            given(mlClient.predict(1L, 20L, "busy", "real", f))
                    .willReturn(Optional.of(new CookingMlClient.Prediction("original", 15.0 + 4 * c, 20.0 + 4 * c, null, null)));
        }
    }

    @Test
    @DisplayName("바쁨 모드: 조리 중 0~20건 21개, 추천은 P50, 60분 초과 또는 10건 이상이면 자동 거절(RESTRICTED)")
    void busy() {
        store();
        given(simulationSpeed.speed()).willReturn(1.0);
        mlAnswers();

        CookingSimulationResponseDto r = service().simulate(20L, KitchenMode.BUSY, 2);

        assertThat(r.points()).hasSize(21);
        assertThat(r.modelVersion()).isEqualTo("original");
        assertThat(r.points().get(0)).isEqualTo(new Point(0, 15.0, 20.0, 15, "AUTO_ELIGIBLE", "MODEL"));
        // P50 = 15 + 4c (+8건 넘으면 3.5씩) ≤ 60 → 9건까지 자동 접수, 10건부터는 조리 중 기준으로 거절
        assertThat(r.points().get(9).decision()).isEqualTo("AUTO_ELIGIBLE");
        assertThat(r.points().get(10).decision()).isEqualTo("RESTRICTED");
        assertThat(r.points().get(20).decision()).isEqualTo("RESTRICTED");
        assertThat(r.autoLimit()).isEqualTo(60);
        assertThat(r.concurrentLimit()).isEqualTo(10);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(doubles = {20, 22, 57, 59, 60, 60.01, 20.001, 121})
    void storeSimulationUsesOrderPolicy(double raw) {
        store();
        given(storeLearning.predict(eq(20L), eq("real"), anyMap())).willReturn(Optional.of(
                new com.main2.delivery.owner.client.StoreCookingModelClient.Prediction("store-real-20-1", raw, raw + 4)));
        for (KitchenMode mode : KitchenMode.values()) {
            var response = service().simulate(20L, mode, 2, "real");
            assertThat(response.points()).hasSize(21);
            for (Point p : response.points()) {
                var expected = CookingPolicy.learned(com.main2.delivery.core.entity.CookingRequestMode.of(mode),
                        p.cookingOrderCount(), raw);
                assertThat(p).isEqualTo(new Point(p.cookingOrderCount(), raw, raw + 4, expected.displayMinutes(),
                        expected.decision().name(), "MODEL", true));
            }
        }
        org.mockito.Mockito.verifyNoInteractions(mlClient);
    }

    @Test
    @DisplayName("ml-python 이 실패하면 나머지는 다시 부르지 않고 가게 통계로 계산")
    void fallback() {
        store();
        given(simulationSpeed.speed()).willReturn(20.0);
        given(mlClient.predict(anyLong(), anyLong(), anyString(), anyString(), anyMap())).willReturn(Optional.empty());

        CookingSimulationResponseDto r = service().simulate(20L, KitchenMode.AUTO, 2);

        verify(mlClient, times(1)).predict(anyLong(), anyLong(), anyString(), anyString(), anyMap());
        assertThat(r.points()).allMatch(p -> p.source().equals("STATS"));
        // 통계: P50 = 가게 중앙값 18 + 3.5 × 조리 중
        assertThat(r.points().get(2).p50()).isEqualTo(25.0);
        assertThat(r.points().get(0).decision()).isEqualTo("AUTO_ELIGIBLE");
        assertThat(r.points().get(15).decision()).isEqualTo("REVIEW");   // 18 + 52.5 = 70.5 → 60분 초과
    }

    @Test
    @DisplayName("업종 없는 가게는 400")
    void noCategory() {
        StoreEntity store = mock(StoreEntity.class);
        given(storeRepository.findById(20L)).willReturn(Optional.of(store));
        given(featureCalculator.simulate(eq(store), eq(2), any())).willReturn(Optional.empty());

        assertThatThrownBy(() -> service().simulate(20L, KitchenMode.BUSY, 2))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(OwnerErrorCode.COOKING_SIMULATION_NO_CATEGORY);
    }
}
