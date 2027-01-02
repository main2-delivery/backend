package com.main2.delivery.store.service.purchaseorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderReceiveRequest;
import com.main2.delivery.store.dto.purchaseorder.ReceiveItemRequest;
import com.main2.delivery.store.repository.InboundRepository;
import com.main2.delivery.store.repository.InboundRepository.RequestedInbound;
import com.main2.delivery.store.repository.PurchaseOrderRepository;
import com.main2.delivery.store.repository.PurchaseOrderRow;
import com.main2.delivery.store.service.inbound.InboundService;

// 발주서 입고 멱등 키: 발주서를 잠근 뒤 같은 번호의 입고가 있으면 다시 입고하지 않는다
//  (일부만 받은 발주서는 상태 확인만으로는 두 번째 입고를 못 막음)
@ExtendWith(MockitoExtension.class)
class ReceiveIdempotencyTest {

    @Mock PurchaseOrderRepository purchaseOrderRepository;
    @Mock InboundRepository inboundRepository;
    @Mock InboundService inboundService;
    @Mock com.main2.delivery.store.repository.SupplierRepository supplierRepository;
    @Mock com.main2.delivery.store.repository.IngredientSupplierRepository ingredientSupplierRepository;
    @Mock org.springframework.context.ApplicationEventPublisher eventPublisher;
    @InjectMocks PurchaseOrderService service;

    private static final String KEY = "req-0000-3333";
    private static final PurchaseOrderReceiveRequest REQ = new PurchaseOrderReceiveRequest(null, null,
            List.of(new ReceiveItemRequest(11L, 500L, 3000L)));

    private void orderLoaded() {
        given(purchaseOrderRepository.findById(5L)).willReturn(Optional.of(new PurchaseOrderRow(5L, 1L, "서울우유",
                PurchaseOrderStatus.PARTIALLY_RECEIVED, null, null, 0, 1, null, null, null)));
        given(purchaseOrderRepository.findItems(5L)).willReturn(List.of());
        given(inboundRepository.findByPurchaseOrder(5L)).willReturn(List.of());
    }

    @Test
    @DisplayName("일부 입고 상태여도 같은 번호의 입고가 있으면 다시 입고하지 않고 지금 발주서를 돌려준다")
    void duplicate_returnsCurrentOrder() {
        given(purchaseOrderRepository.findStatusForUpdate(5L)).willReturn(Optional.of(PurchaseOrderStatus.PARTIALLY_RECEIVED));
        given(inboundRepository.findByRequestId(KEY)).willReturn(Optional.of(new RequestedInbound(7L, 5L)));
        orderLoaded();

        assertThat(service.receive(5L, REQ, KEY).purchaseOrderId()).isEqualTo(5L);

        verify(inboundService, never()).record(any(), any(), any(), any(), any(), any());
        InOrder order = inOrder(purchaseOrderRepository, inboundRepository);
        order.verify(purchaseOrderRepository).findStatusForUpdate(5L);   // 발주서를 먼저 잠그고
        order.verify(inboundRepository).findByRequestId(KEY);            // 그다음 번호 확인
    }

    @Test
    @DisplayName("같은 번호가 다른 발주서·직접 입고에 쓰였으면 409")
    void duplicate_otherTarget() {
        given(purchaseOrderRepository.findStatusForUpdate(5L)).willReturn(Optional.of(PurchaseOrderStatus.CONFIRMED));
        given(inboundRepository.findByRequestId(KEY)).willReturn(Optional.of(new RequestedInbound(7L, null)));

        assertThatThrownBy(() -> service.receive(5L, REQ, KEY)).isInstanceOf(BusinessException.class);
        verify(inboundService, never()).record(any(), any(), any(), any(), any(), any());
    }
}
