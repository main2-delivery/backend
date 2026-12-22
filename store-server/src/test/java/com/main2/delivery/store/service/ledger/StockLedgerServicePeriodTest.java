package com.main2.delivery.store.service.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.ledger.LedgerPeriodResponse;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.LedgerRow;
import com.main2.delivery.store.repository.LedgerSearch;
import com.main2.delivery.store.repository.StockLedgerRepository;
import com.main2.delivery.store.service.correction.StocktakeIntervalRecorder;

// 기간 원장 (원장 탭): 오래된 순 전부·500줄 상한·기초·기말
@ExtendWith(MockitoExtension.class)
class StockLedgerServicePeriodTest {

    @Mock IngredientRepository ingredientRepository;
    @Mock StockLedgerRepository stockLedgerRepository;
    @Mock StocktakeIntervalRecorder stocktakeIntervalRecorder;
    @Mock org.springframework.context.ApplicationEventPublisher eventPublisher;
    @InjectMocks StockLedgerService service;

    private static final LocalDate DAY = LocalDate.of(2026, 12, 22);

    private static LedgerRow row(long id, long stockAfter) {
        return new LedgerRow(id, 10L, "등심", "g", LedgerType.DEDUCT, -100, stockAfter, null, null, 1L,
                LocalDateTime.of(2026, 12, 22, 12, 0));
    }

    @Test
    @DisplayName("재료를 고르면 기초는 시작일 0시 직전, 기말은 종료 다음 날 0시 직전 재고")
    void 기초_기말() {
        given(stockLedgerRepository.searchOldestFirst(any())).willReturn(List.of(row(1, 900), row(2, 800)));
        given(stockLedgerRepository.findStockBefore(10L, DAY.atStartOfDay())).willReturn(Optional.of(1000L));
        given(stockLedgerRepository.findStockBefore(10L, DAY.plusDays(1).atStartOfDay())).willReturn(Optional.of(800L));

        LedgerPeriodResponse res = service.getLedgerPeriod(10L, null, DAY, DAY);

        assertThat(res.opening()).isEqualTo(1000L);
        assertThat(res.closing()).isEqualTo(800L);
        assertThat(res.items()).hasSize(2);
        assertThat(res.truncated()).isFalse();

        ArgumentCaptor<LedgerSearch> search = ArgumentCaptor.forClass(LedgerSearch.class);
        verify(stockLedgerRepository).searchOldestFirst(search.capture());
        assertThat(search.getValue().fromInclusive()).isEqualTo(DAY.atStartOfDay());
        assertThat(search.getValue().toExclusive()).isEqualTo(DAY.plusDays(1).atStartOfDay());
        assertThat(search.getValue().limit()).isEqualTo(StockLedgerService.PERIOD_LIMIT + 1);
    }

    @Test
    @DisplayName("시작 전 기록이 없으면 기초는 0")
    void 기록_없으면_기초_0() {
        given(stockLedgerRepository.searchOldestFirst(any())).willReturn(List.of());
        given(stockLedgerRepository.findStockBefore(eq(10L), any())).willReturn(Optional.empty());

        LedgerPeriodResponse res = service.getLedgerPeriod(10L, null, DAY, DAY);

        assertThat(res.opening()).isZero();
        assertThat(res.closing()).isZero();
    }

    @Test
    @DisplayName("재료를 안 고르면 기초·기말은 null 이고 재고를 따로 조회하지 않는다")
    void 전체_재료() {
        given(stockLedgerRepository.searchOldestFirst(any())).willReturn(List.of(row(1, 900)));

        LedgerPeriodResponse res = service.getLedgerPeriod(null, null, DAY, DAY);

        assertThat(res.opening()).isNull();
        assertThat(res.closing()).isNull();
        verify(stockLedgerRepository, never()).findStockBefore(anyLong(), any());
    }

    @Test
    @DisplayName("501줄이 오면 500줄만 주고 truncated")
    void 상한() {
        List<LedgerRow> rows = LongStream.rangeClosed(1, 501).mapToObj(i -> row(i, 0)).toList();
        given(stockLedgerRepository.searchOldestFirst(any())).willReturn(rows);

        LedgerPeriodResponse res = service.getLedgerPeriod(null, null, DAY, DAY);

        assertThat(res.items()).hasSize(500);
        assertThat(res.truncated()).isTrue();
        assertThat(res.items().get(499).ledgerId()).isEqualTo(500L);
    }

    @Test
    @DisplayName("시작일이 종료일보다 늦으면 400")
    void 기간_역순() {
        assertThatThrownBy(() -> service.getLedgerPeriod(null, null, DAY, DAY.minusDays(1)))
                .isInstanceOf(BusinessException.class);
    }
}
