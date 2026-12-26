package com.main2.delivery.owner.service.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.owner.dto.order.OrderAcceptRequestDto;
import com.main2.delivery.owner.dto.order.OrderRejectRequestDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.kitchen.CookingPredictionRepository;
import com.main2.delivery.owner.service.kitchen.AutoAction;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 입력 검사와 동시 수정(낙관적 락) 처리 확인
@ExtendWith(MockitoExtension.class)
class OwnerOrderServiceTest {

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock StoreOwnershipChecker storeOwnershipChecker;
    @Mock OwnerOrderChanger ownerOrderChanger;
    @Mock OrderSseService orderSseService;
    @Mock SimulationSpeed simulationSpeed;
    @Mock CookingPredictionRepository cookingPredictionRepository;
    @Mock AutoAction autoAction;
    @Mock com.main2.delivery.owner.service.kitchen.CookingPredictionService predictions;
    @InjectMocks OwnerOrderService service;

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("조리 예상 시간이 없거나 5~120분 밖이면 400 (DUDU-86)")
    void invalidCookingMinutes() {
        assertError(() -> service.accept(1L, 10L, new OrderAcceptRequestDto(null)), OwnerErrorCode.ORDER_INVALID_COOKING_MINUTES);
        assertError(() -> service.accept(1L, 10L, new OrderAcceptRequestDto(4)), OwnerErrorCode.ORDER_INVALID_COOKING_MINUTES);
        assertError(() -> service.accept(1L, 10L, new OrderAcceptRequestDto(121)), OwnerErrorCode.ORDER_INVALID_COOKING_MINUTES);
        verify(ownerOrderChanger, never()).accept(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("조리 예상 시간 경계값 5분·120분은 접수된다 (DUDU-86)")
    void boundaryCookingMinutes() {
        given(ownerOrderChanger.accept(anyLong(), anyLong(), anyInt()))
                .willReturn(OrderEntity.builder().menuAmount(10000).build());

        service.accept(1L, 10L, new OrderAcceptRequestDto(5));
        service.accept(1L, 10L, new OrderAcceptRequestDto(120));

        verify(ownerOrderChanger).accept(1L, 10L, 5);
        verify(ownerOrderChanger).accept(1L, 10L, 120);
    }

    @Test
    @DisplayName("매장 학습 적용 주문 (DUDU-116): 화면이 다른 시간을 보내도 저장한 AI 안내 시간(22분)으로 접수, 일반 주문은 보낸 값")
    void learnedMinutesFixed() {
        given(ownerOrderChanger.accept(anyLong(), anyLong(), anyInt()))
                .willReturn(OrderEntity.builder().menuAmount(10000).build());
        java.util.Map<String, Object> f = java.util.Map.of("cooking_order_count", 0);
        given(cookingPredictionRepository.findById(10L)).willReturn(java.util.Optional.of(
                com.main2.delivery.core.entity.CookingPredictionEntity.predicted(10L, 20L,
                        com.main2.delivery.core.entity.CookingRequestMode.BUSY,
                        com.main2.delivery.core.entity.CookingPredictionSource.MODEL, "store-demo-20-1", 22.0, 26.0, 22,
                        com.main2.delivery.core.entity.CookingDecision.AUTO_ELIGIBLE, f, java.time.LocalDateTime.now())));
        given(cookingPredictionRepository.findById(11L)).willReturn(java.util.Optional.of(
                com.main2.delivery.core.entity.CookingPredictionEntity.predicted(11L, 20L,
                        com.main2.delivery.core.entity.CookingRequestMode.NORMAL,
                        com.main2.delivery.core.entity.CookingPredictionSource.MODEL, "original", 20.0, 24.0, 20,
                        com.main2.delivery.core.entity.CookingDecision.MANUAL, f, java.time.LocalDateTime.now())));

        service.accept(1L, 10L, new OrderAcceptRequestDto(15));
        service.accept(1L, 11L, new OrderAcceptRequestDto(15));

        verify(ownerOrderChanger).accept(1L, 10L, 22);
        verify(ownerOrderChanger).accept(1L, 11L, 15);
    }

    @Test
    void waitForPrediction() {
        OrderEntity order = org.mockito.Mockito.mock(OrderEntity.class);
        var store = org.mockito.Mockito.mock(com.main2.delivery.core.entity.StoreEntity.class);
        given(orderRepository.findById(10L)).willReturn(java.util.Optional.of(order));
        given(order.getStatus()).willReturn(com.main2.delivery.core.entity.OrderStatus.PENDING);
        given(order.getStore()).willReturn(store);
        given(predictions.predictionWaitMillis(order)).willReturn(500L);
        assertError(() -> service.accept(1L, 10L, new OrderAcceptRequestDto(15)), OwnerErrorCode.ORDER_CONCURRENT_UPDATE);
        verify(ownerOrderChanger, never()).accept(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("거절 사유가 비어 있으면 400")
    void blankRejectReason() {
        assertError(() -> service.reject(1L, 10L, new OrderRejectRequestDto("  ", null)), OwnerErrorCode.ORDER_INVALID_REJECT_REASON);
    }

    @Test
    @DisplayName("고객 취소와 동시에 접수해서 version 이 먼저 바뀌면 409")
    void concurrentUpdate() {
        given(ownerOrderChanger.accept(1L, 10L, 15))
                .willThrow(new ObjectOptimisticLockingFailureException("OrderEntity", 10L));

        assertError(() -> service.accept(1L, 10L, new OrderAcceptRequestDto(15)), OwnerErrorCode.ORDER_CONCURRENT_UPDATE);
    }
}
