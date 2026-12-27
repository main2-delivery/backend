package com.main2.delivery.store.service.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.ledger.AdjustRequest;
import com.main2.delivery.store.dto.ledger.AdjustResponse;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.IngredientRepository.StockLevel;
import com.main2.delivery.store.repository.StockLedgerRepository;
import com.main2.delivery.store.repository.StockLedgerRepository.RequestedAdjust;
import com.main2.delivery.store.service.correction.StocktakeIntervalRecorder;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

// 조정 멱등 키: 재료를 잠근 뒤 같은 번호의 조정이 있으면 다시 하지 않는다 (원장·실사 구간 한 번만)
@ExtendWith(MockitoExtension.class)
class AdjustIdempotencyTest {

    @Mock IngredientRepository ingredientRepository;
    @Mock StockLedgerRepository stockLedgerRepository;
    @Mock StocktakeIntervalRecorder stocktakeIntervalRecorder;
    @Mock ApplicationEventPublisher eventPublisher;
    @InjectMocks StockLedgerService service;

    private static final String KEY = "req-0000-2222";

    @BeforeEach
    void tenant() {
        TenantContext.set(new CurrentTenant(1L, "ddip_store_1"));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("같은 번호로 이미 조정했으면 그 결과를 돌려주고 재고·원장·실사 구간·신호는 그대로")
    void duplicate_returnsFirst() {
        given(ingredientRepository.findLevelForUpdate(3L)).willReturn(Optional.of(new StockLevel(400L, 417L)));
        given(stockLedgerRepository.findAdjustByRequestId(KEY)).willReturn(Optional.of(new RequestedAdjust(3L, -100L, 400L, "STOCKTAKE")));

        AdjustResponse r = service.adjust(3L, new AdjustRequest(400L, AdjustReason.STOCKTAKE), KEY);

        assertThat(r.delta()).isEqualTo(-100L);
        assertThat(r.stockAfter()).isEqualTo(400L);
        verify(ingredientRepository, never()).updateStock(anyLong(), anyLong());
        verify(stockLedgerRepository, never()).insertReturningId(any(), any());
        verifyNoInteractions(stocktakeIntervalRecorder, eventPublisher);
    }

    @Test
    @DisplayName("같은 번호가 다른 재료 조정에 쓰였으면 409")
    void duplicate_otherIngredient() {
        given(ingredientRepository.findLevelForUpdate(3L)).willReturn(Optional.of(new StockLevel(400L, 417L)));
        given(stockLedgerRepository.findAdjustByRequestId(KEY)).willReturn(Optional.of(new RequestedAdjust(9L, -1L, 5L, "OTHER")));

        assertThatThrownBy(() -> service.adjust(3L, new AdjustRequest(400L, AdjustReason.STOCKTAKE), KEY))
                .isInstanceOf(BusinessException.class);
    }
}
