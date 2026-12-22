package com.main2.delivery.owner.event;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventType;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.repository.order.ProcessedEventRepository;
import com.main2.delivery.owner.service.kitchen.NewOrderCookingFlow;
import com.main2.delivery.owner.service.order.OrderSseService;
import com.main2.delivery.owner.service.order.OwnerOrderService;
import com.main2.delivery.owner.service.settlement.SettlementRecorder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 고객 서버에서 온 주문 이벤트를 점주 화면(SSE)으로 넘기는지, 같은 이벤트를 한 번만 처리하는지 확인
@ExtendWith(MockitoExtension.class)
class OrderEventHandlerTest {

    @Mock ProcessedEventRepository processedEventRepository;
    @Mock OwnerOrderService ownerOrderService;
    @Mock OrderSseService orderSseService;
    @Mock SettlementRecorder settlementRecorder;
    @Mock NewOrderCookingFlow newOrderCookingFlow;
    @InjectMocks OrderEventHandler handler;

    private OrderEvent event(OrderEventType type, OrderStatus status, Map<String, Object> payload) {
        return new OrderEvent("e-1", type, Instant.now(), 10L, 20L, 30L, status, payload);
    }

    @Test
    @DisplayName("새 주문이면 주문서를 만들어 그 가게 화면에 new-order 로 보낸다")
    void created() {
        OwnerOrderResponseDto card = OwnerOrderResponseDto.builder().orderId(10L).build();
        given(processedEventRepository.markProcessed("e-1")).willReturn(true);
        given(ownerOrderService.getOrderCard(10L)).willReturn(card);

        handler.handle(event(OrderEventType.ORDER_CREATED, OrderStatus.PENDING, Map.of()));

        verify(orderSseService).push(20L, "new-order", card);
    }

    @Test
    @DisplayName("고객 취소면 order-status(CANCELED) 로 보낸다")
    void canceled() {
        given(processedEventRepository.markProcessed("e-1")).willReturn(true);

        handler.handle(event(OrderEventType.ORDER_CANCELED, OrderStatus.CANCELED, Map.of("reason", "고객 요청")));

        verify(orderSseService).push(eq(20L), eq("order-status"), any());
    }

    @Test
    @DisplayName("이미 처리한 eventId 는 다시 보내지 않는다")
    void duplicate() {
        given(processedEventRepository.markProcessed("e-1")).willReturn(false);

        handler.handle(event(OrderEventType.ORDER_CREATED, OrderStatus.PENDING, Map.of()));

        verify(ownerOrderService, never()).getOrderCard(anyLong());
        verify(orderSseService, never()).push(anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("처리 중 실패하면 처리 기록을 지우고 예외를 다시 던진다 (MQ 재시도 때 다시 처리, #106)")
    void failureUnmarks() {
        given(processedEventRepository.markProcessed("e-1")).willReturn(true);
        given(ownerOrderService.getOrderCard(10L)).willThrow(new IllegalStateException("DB 오류"));

        assertThatThrownBy(() -> handler.handle(event(OrderEventType.ORDER_CREATED, OrderStatus.PENDING, Map.of())))
                .isInstanceOf(IllegalStateException.class);

        verify(processedEventRepository).unmark("e-1");
    }

    @Test
    @DisplayName("성공하면 처리 기록을 지우지 않는다 (#106)")
    void successKeepsMark() {
        OwnerOrderResponseDto card = OwnerOrderResponseDto.builder().orderId(10L).build();
        given(processedEventRepository.markProcessed("e-1")).willReturn(true);
        given(ownerOrderService.getOrderCard(10L)).willReturn(card);

        handler.handle(event(OrderEventType.ORDER_CREATED, OrderStatus.PENDING, Map.of()));

        verify(processedEventRepository, never()).unmark(anyString());
    }

    @Test
    @DisplayName("배달 완료면 주문판 상태를 보내고 정산 원장을 저장한다 (DUDU-114)")
    void deliveryCompletedRecordsSettlement() {
        given(processedEventRepository.markProcessed("e-1")).willReturn(true);

        handler.handle(event(OrderEventType.DELIVERY_COMPLETED, OrderStatus.DELIVERED, Map.of()));

        verify(orderSseService).push(eq(20L), eq("order-status"), any());
        verify(settlementRecorder).record(10L);
    }
}
