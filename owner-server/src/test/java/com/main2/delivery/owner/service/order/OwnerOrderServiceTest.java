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
