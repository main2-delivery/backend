package com.main2.delivery.store.service.correction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.client.StockCorrectionClient;
import com.main2.delivery.store.client.StockCorrectionClient.FitRequest;
import com.main2.delivery.store.client.StockCorrectionClient.FitResult;
import com.main2.delivery.store.client.StockCorrectionClient.IngredientOut;
import com.main2.delivery.store.client.StockCorrectionClient.MenuOut;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.CorrectionRow;
import com.main2.delivery.store.repository.CorrectionSuggestionRepository;
import com.main2.delivery.store.repository.RecipeRepository;
import com.main2.delivery.store.repository.StocktakeInterval;
import com.main2.delivery.store.repository.StocktakeIntervalRepository;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

// 실사 보정: 계산 요청·저장, 점주 반영·나중에 (DUDU-65)
@ExtendWith(MockitoExtension.class)
class StockCorrectionServiceTest {

    @Mock StocktakeIntervalRepository intervalRepository;
    @Mock RecipeRepository recipeRepository;
    @Mock CorrectionSuggestionRepository suggestionRepository;
    @Mock StockCorrectionClient client;
    @Mock CorrectionWriter writer;
    @InjectMocks StockCorrectionService service;

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 1, 4, 21, 30);

    @BeforeEach
    void tenant(){
        TenantContext.set(new CurrentTenant(1818833105L, "ddip_store_1818833105"));
    }

    @AfterEach
    void clear(){
        TenantContext.clear();
    }

    private static StocktakeInterval interval(int startDay, int endDay){
        return new StocktakeInterval((long) endDay, 2L, 1L, 2L, T0.plusDays(startDay), T0.plusDays(endDay),
                100_000L, 9_800L, 12_000L, 0L, 102_200L, Map.of(42528L, 420L));
    }

    private static CorrectionRow row(String status){
        return new CorrectionRow(7L, 2L, "우유", "ml", 42528L, "카페 라떼", T0, 60, 220L, new BigDecimal("1.07800"),
                new BigDecimal("0.02800"), new BigDecimal("1.02000"), new BigDecimal("280.00"), 237L, true, status, null);
    }

    @Test
    @DisplayName("재료의 실사 구간 전부와 지금 레시피를 보내고, 계산되면 결과를 저장한다")
    void recompute_sendsAllIntervalsAndSaves(){
        given(recipeRepository.findQuantitiesByIngredient(2L)).willReturn(Map.of(42528L, 220L, 42532L, 180L));
        given(intervalRepository.findAll(2L)).willReturn(List.of(interval(0, 6), interval(6, 11), interval(11, 17)));
        IngredientOut out = new IngredientOut(2L, 3, true, 1.02, 280.0,
                List.of(new MenuOut(42528L, 1.078, 0.028, 220L, 237L, true), new MenuOut(42532L, 1.0, 0.03, 180L, 180L, false)));
        given(client.fit(any())).willReturn(new FitResult(1, List.of(out)));

        service.recompute(2L);

        ArgumentCaptor<FitRequest> sent = ArgumentCaptor.forClass(FitRequest.class);
        verify(client).fit(sent.capture());
        assertThat(sent.getValue().storeId()).isEqualTo(1818833105L);
        assertThat(sent.getValue().ingredients().get(0).intervals()).hasSize(3);
        assertThat(sent.getValue().ingredients().get(0).recipe()).containsEntry(42528L, 220L);
        verify(writer).save(2L, out);
    }

    @Test
    @DisplayName("구간이 모자라 계산하지 않았으면 저장하지 않는다")
    void recompute_notComputed_noSave(){
        given(recipeRepository.findQuantitiesByIngredient(2L)).willReturn(Map.of(42528L, 220L));
        given(intervalRepository.findAll(2L)).willReturn(List.of(interval(0, 6)));
        given(client.fit(any())).willReturn(new FitResult(1, List.of(new IngredientOut(2L, 1, false, null, null, List.of()))));

        service.recompute(2L);

        verifyNoInteractions(writer);
    }

    @Test
    @DisplayName("이 재료를 쓰는 레시피가 없으면 ml-python 을 부르지 않는다")
    void recompute_noRecipe_noCall(){
        given(recipeRepository.findQuantitiesByIngredient(5L)).willReturn(Map.of());

        service.recompute(5L);

        verifyNoInteractions(client, writer);
    }

    @Test
    @DisplayName("반영하면 레시피를 제안 값으로 바꾸고 APPLIED 로 남긴다")
    void apply_updatesRecipe(){
        given(suggestionRepository.findByIdForUpdate(7L)).willReturn(Optional.of(row("PENDING")), Optional.of(row("APPLIED")));
        given(recipeRepository.updateQuantityIf(42528L, 2L, 220L, 237L)).willReturn(1);

        assertThat(service.apply(7L).status()).isEqualTo("APPLIED");

        verify(suggestionRepository).respond(7L, "APPLIED");
    }

    @Test
    @DisplayName("제안 뒤에 레시피가 바뀌었으면 반영을 막고 SUPERSEDED 로 닫는다 (409)")
    void apply_staleRecipe(){
        given(suggestionRepository.findByIdForUpdate(7L)).willReturn(Optional.of(row("PENDING")));
        given(recipeRepository.updateQuantityIf(42528L, 2L, 220L, 237L)).willReturn(0);

        assertThatThrownBy(() -> service.apply(7L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(StoreErrorCode.CORRECTION_STALE);
        verify(suggestionRepository).respond(7L, "SUPERSEDED");
    }

    @Test
    @DisplayName("이미 처리한 제안은 반영·나중에 둘 다 막는다 (409)")
    void notPending(){
        given(suggestionRepository.findByIdForUpdate(7L)).willReturn(Optional.of(row("APPLIED")));

        assertThatThrownBy(() -> service.apply(7L)).extracting("errorCode").isEqualTo(StoreErrorCode.CORRECTION_NOT_PENDING);
        assertThatThrownBy(() -> service.dismiss(7L)).extracting("errorCode").isEqualTo(StoreErrorCode.CORRECTION_NOT_PENDING);
        verify(recipeRepository, never()).updateQuantityIf(anyLong(), anyLong(), anyLong(), anyLong());
    }

    @Test
    @DisplayName("나중에: 레시피는 그대로 두고 DISMISSED 로 남긴다")
    void dismiss(){
        given(suggestionRepository.findByIdForUpdate(7L)).willReturn(Optional.of(row("PENDING")), Optional.of(row("DISMISSED")));

        assertThat(service.dismiss(7L).status()).isEqualTo("DISMISSED");

        verify(suggestionRepository).respond(eq(7L), eq("DISMISSED"));
        verify(recipeRepository, never()).updateQuantityIf(anyLong(), anyLong(), anyLong(), anyLong());
    }
}
