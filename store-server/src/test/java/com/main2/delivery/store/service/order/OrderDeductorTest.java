package com.main2.delivery.store.service.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.IngredientRepository.StockLevel;
import com.main2.delivery.store.repository.OrderDeductionRepository;
import com.main2.delivery.store.repository.RecipeLine;
import com.main2.delivery.store.repository.RecipeRepository;
import com.main2.delivery.store.repository.StockLedgerRepository;

// 주문 차감: 메뉴별 판매 수 기록 (실사 보정 학습용, DUDU-65)
@ExtendWith(MockitoExtension.class)
class OrderDeductorTest {

    @Mock OrderDeductionRepository orderDeductionRepository;
    @Mock RecipeRepository recipeRepository;
    @Mock IngredientRepository ingredientRepository;
    @Mock StockLedgerRepository stockLedgerRepository;
    @InjectMocks OrderDeductor orderDeductor;

    private static final Instant ACCEPTED_AT = Instant.parse("2026-12-22T03:00:00Z");

    @Test
    @DisplayName("같은 메뉴가 두 줄로 와도 합쳐서 메뉴별 판매 수를 한 번 기록한다")
    @SuppressWarnings("unchecked")
    void insertItems_mergedByMenu() {
        given(orderDeductionRepository.markIfFirst(1L, ACCEPTED_AT)).willReturn(true);
        given(recipeRepository.findLinesByMenuIds(any())).willReturn(List.of());

        orderDeductor.deduct(1L, ACCEPTED_AT, List.of(new OrderItem(10L, 2), new OrderItem(20L, 1), new OrderItem(10L, 1)));

        ArgumentCaptor<Map<Long, Long>> counts = ArgumentCaptor.forClass(Map.class);
        verify(orderDeductionRepository).insertItems(eq(1L), counts.capture());
        assertThat(counts.getValue()).containsExactlyInAnyOrderEntriesOf(Map.of(10L, 3L, 20L, 1L));
    }

    @Test
    @DisplayName("레시피가 없는 메뉴도 판매 수는 기록한다 (재고는 빼지 않음)")
    void insertItems_withoutRecipe() {
        given(orderDeductionRepository.markIfFirst(2L, ACCEPTED_AT)).willReturn(true);
        given(recipeRepository.findLinesByMenuIds(any())).willReturn(List.of());

        orderDeductor.deduct(2L, ACCEPTED_AT, List.of(new OrderItem(30L, 4)));

        verify(orderDeductionRepository).insertItems(2L, Map.of(30L, 4L));
        verify(ingredientRepository, never()).addStock(anyLong(), anyLong());
        verifyNoInteractions(stockLedgerRepository);
    }

    @Test
    @DisplayName("이미 처리한 주문이 또 오면 판매 수도 다시 기록하지 않는다")
    void duplicateOrder_noInsert() {
        given(orderDeductionRepository.markIfFirst(3L, ACCEPTED_AT)).willReturn(false);

        orderDeductor.deduct(3L, ACCEPTED_AT, List.of(new OrderItem(10L, 1)));

        verify(orderDeductionRepository, never()).insertItems(anyLong(), anyMap());
        verifyNoInteractions(recipeRepository, ingredientRepository, stockLedgerRepository);
    }

    @Test
    @DisplayName("품목이 비어 있으면 판매 수를 기록하지 않는다")
    void emptyItems_noInsert() {
        given(orderDeductionRepository.markIfFirst(4L, ACCEPTED_AT)).willReturn(true);

        orderDeductor.deduct(4L, ACCEPTED_AT, List.of());

        verify(orderDeductionRepository, never()).insertItems(anyLong(), anyMap());
    }

    @Test
    @DisplayName("판매 수 기록과 함께 레시피대로 재고도 뺀다")
    void insertItems_andDeduct() {
        given(orderDeductionRepository.markIfFirst(5L, ACCEPTED_AT)).willReturn(true);
        given(recipeRepository.findLinesByMenuIds(any())).willReturn(List.of(new RecipeLine(10L, 100L, 220L)));
        given(ingredientRepository.addStock(100L, -440L)).willReturn(1);
        given(ingredientRepository.findLevelForUpdate(100L)).willReturn(Optional.of(new StockLevel(560L, 100L)));

        List<Long> crossed = orderDeductor.deduct(5L, ACCEPTED_AT, List.of(new OrderItem(10L, 2)));

        verify(orderDeductionRepository).insertItems(5L, Map.of(10L, 2L));
        verify(ingredientRepository).addStock(100L, -440L);
        verify(stockLedgerRepository).insert(any());
        assertThat(crossed).isEmpty();   // 1000 → 560, 안전재고 100 위
    }

    @Test
    @DisplayName("안전재고 위에서 밑으로 떨어진 재료만 돌려준다 (이미 밑이던 재료는 빼고)")
    void crossedBelowSafety() {
        given(orderDeductionRepository.markIfFirst(6L, ACCEPTED_AT)).willReturn(true);
        given(recipeRepository.findLinesByMenuIds(any())).willReturn(List.of(
                new RecipeLine(10L, 100L, 200L), new RecipeLine(10L, 200L, 10L), new RecipeLine(10L, 300L, 10L)));
        given(ingredientRepository.addStock(anyLong(), anyLong())).willReturn(1);
        // 100: 1100 → 900 (안전 1000) 떨어짐 / 200: 50 → 40 (안전 100) 이미 밑 / 300: 1000 → 990 (안전 1000) 딱 안전재고에서 밑으로
        given(ingredientRepository.findLevelForUpdate(100L)).willReturn(Optional.of(new StockLevel(900L, 1000L)));
        given(ingredientRepository.findLevelForUpdate(200L)).willReturn(Optional.of(new StockLevel(40L, 100L)));
        given(ingredientRepository.findLevelForUpdate(300L)).willReturn(Optional.of(new StockLevel(990L, 1000L)));

        assertThat(orderDeductor.deduct(6L, ACCEPTED_AT, List.of(new OrderItem(10L, 1)))).containsExactly(100L, 300L);
    }

    @Test
    @DisplayName("안전재고가 0이면 재고가 마이너스가 돼도 트리거 없음")
    void zeroSafety_noTrigger() {
        assertThat(StockLevel.crossedBelow(5, -3, 0)).isFalse();
        assertThat(StockLevel.crossedBelow(5, 4, 5)).isTrue();
        assertThat(StockLevel.crossedBelow(4, 3, 5)).isFalse();
    }
}
