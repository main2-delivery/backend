package com.main2.delivery.store.service.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.inbound.InboundCreateRequest;
import com.main2.delivery.store.dto.inbound.InboundItemRequest;
import com.main2.delivery.store.repository.InboundRepository;
import com.main2.delivery.store.repository.InboundRepository.RequestedInbound;
import com.main2.delivery.store.repository.InboundRow;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.StockLedgerRepository;
import com.main2.delivery.store.repository.SupplierRepository;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

// 직접 입고 멱등 키: 같은 요청 번호가 또 오면 새로 입고하지 않고 첫 입고를 돌려준다
@ExtendWith(MockitoExtension.class)
class InboundIdempotencyTest {

    @Mock InboundRepository inboundRepository;
    @Mock IngredientRepository ingredientRepository;
    @Mock SupplierRepository supplierRepository;
    @Mock StockLedgerRepository stockLedgerRepository;
    @InjectMocks InboundService service;

    private static final String KEY = "req-0000-1111";
    private static final InboundCreateRequest REQ = new InboundCreateRequest(null, null, null,
            List.of(new InboundItemRequest(100L, 500L, 3000L)));

    @BeforeEach
    void tenant() {
        TenantContext.set(new CurrentTenant(1L, "ddip_store_1"));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private static InboundRow row(long id, Long poId) {
        return new InboundRow(id, null, null, poId, 3000, 1, null, LocalDateTime.now(), LocalDateTime.now());
    }

    @Test
    @DisplayName("같은 번호가 이미 있으면(UNIQUE 에 걸림) 재고를 건드리지 않고 그때 만든 입고를 돌려준다")
    void duplicate_returnsFirst() {
        given(inboundRepository.save(any(), any(), anyLong(), any(), any(), eq(KEY))).willThrow(new DuplicateKeyException("uk_inbound_request"));
        given(inboundRepository.findByRequestId(KEY)).willReturn(Optional.of(new RequestedInbound(7L, null)));
        given(inboundRepository.findById(7L)).willReturn(Optional.of(row(7L, null)));
        given(inboundRepository.findItems(7L)).willReturn(List.of());

        assertThat(service.create(REQ, KEY).inboundId()).isEqualTo(7L);
        verify(ingredientRepository, never()).addStock(anyLong(), anyLong());
        verify(stockLedgerRepository, never()).insert(any());
    }

    @Test
    @DisplayName("같은 번호가 발주서 입고에 쓰였으면 409")
    void duplicate_usedByPurchaseOrder() {
        given(inboundRepository.save(any(), any(), anyLong(), any(), any(), eq(KEY))).willThrow(new DuplicateKeyException("uk_inbound_request"));
        given(inboundRepository.findByRequestId(KEY)).willReturn(Optional.of(new RequestedInbound(7L, 3L)));

        assertThatThrownBy(() -> service.create(REQ, KEY)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("처음 온 번호는 번호와 함께 저장하고 재고를 늘린다")
    void first_savesWithKey() {
        given(inboundRepository.save(any(), any(), anyLong(), any(), any(), eq(KEY))).willReturn(7L);
        given(ingredientRepository.addStock(100L, 500L)).willReturn(1);
        given(ingredientRepository.findStockForUpdate(100L)).willReturn(Optional.of(1500L));
        given(inboundRepository.findById(7L)).willReturn(Optional.of(row(7L, null)));
        given(inboundRepository.findItems(7L)).willReturn(List.of());

        service.create(REQ, KEY);

        verify(ingredientRepository).addStock(100L, 500L);
        verify(stockLedgerRepository).insert(any());
    }
}
