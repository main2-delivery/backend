package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.StoreKitchenEntity;
import com.main2.delivery.owner.dto.kitchen.KitchenStatusResponseDto;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;

@ExtendWith(MockitoExtension.class)
class KitchenModeServiceTest {

    @Mock StoreOwnershipChecker storeOwnershipChecker;
    @Mock KitchenStateWriter kitchenStateWriter;
    @Mock NewOrderCookingFlow newOrderCookingFlow;
    @Mock OrderRepository orderRepository;
    @InjectMocks KitchenModeService service;

    private static StoreKitchenEntity kitchen(KitchenMode mode) {
        StoreKitchenEntity k = StoreKitchenEntity.of(20L);
        k.changeMode(mode, LocalDateTime.now());
        return k;
    }

    @Test
    @DisplayName("모드를 바꾸면 접수 대기 주문을 다시 처리해 자동 처리를 예약한 수를 돌려준다")
    void change() {
        given(kitchenStateWriter.kitchen(20L)).willReturn(kitchen(KitchenMode.MANUAL));
        given(kitchenStateWriter.changeMode(eq(20L), eq(KitchenMode.BUSY), any())).willReturn(kitchen(KitchenMode.BUSY));
        OrderEntity a = mock(OrderEntity.class);
        OrderEntity b = mock(OrderEntity.class);
        given(a.getId()).willReturn(10L);
        given(b.getId()).willReturn(11L);
        given(orderRepository.findByStoreIdAndStatusInOrderByIdAsc(eq(20L), any())).willReturn(List.of(a, b));
        given(newOrderCookingFlow.handle(10L, 20L)).willReturn(true);
        given(newOrderCookingFlow.handle(11L, 20L)).willReturn(false);

        KitchenStatusResponseDto result = service.changeMode(1L, 20L, "BUSY");

        verify(storeOwnershipChecker).checkMyStore(1L, 20L);
        assertThat(result.getMode()).isEqualTo("BUSY");
        assertThat(result.getScheduledCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 모드로 다시 바꾸면 대기 주문을 다시 예약하지 않는다 (중복 예약 방지)")
    void same() {
        given(kitchenStateWriter.kitchen(20L)).willReturn(kitchen(KitchenMode.AUTO));
        given(kitchenStateWriter.changeMode(eq(20L), eq(KitchenMode.AUTO), any())).willReturn(kitchen(KitchenMode.AUTO));

        assertThat(service.changeMode(1L, 20L, "AUTO").getScheduledCount()).isZero();
        verifyNoInteractions(newOrderCookingFlow, orderRepository);
    }

    @Test
    @DisplayName("모르는 모드·빈 값이면 400 (아무것도 바꾸지 않음)")
    void invalid() {
        assertThatThrownBy(() -> service.changeMode(1L, 20L, null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.changeMode(1L, 20L, "busy")).isInstanceOf(BusinessException.class);
        verifyNoInteractions(kitchenStateWriter);
    }
}
