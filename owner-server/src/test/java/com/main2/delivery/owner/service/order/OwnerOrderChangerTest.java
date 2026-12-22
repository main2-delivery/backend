package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.core.entity.CookingAcceptKind;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventType;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.kitchen.CookingRecordWriter;
import com.main2.delivery.owner.service.menu.MenuService;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 주문 상태 전환 규칙 확인 (DB 없이 가짜 리포지토리로 실행)
@ExtendWith(MockitoExtension.class)
class OwnerOrderChangerTest {

    private static final Long OWNER_ID = 1L;

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock MenuService menuService;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock CookingRecordWriter cookingRecordWriter;
    @Mock SimulationSpeed simulationSpeed;
    @Spy StoreOwnershipChecker storeOwnershipChecker = new StoreOwnershipChecker(null);   // isMine 은 실제 규칙으로
    @InjectMocks OwnerOrderChanger changer;

    private OrderEntity order(Long ownerId, OrderStatus status) {
        OwnerEntity owner = mock(OwnerEntity.class);
        lenient().when(owner.getId()).thenReturn(ownerId);   // 서버가 부르는 자동 접수·거절은 소유자를 안 봄
        StoreEntity store = StoreEntity.builder().owner(owner).storeName("띱치킨").address("안양시")
                .lat(BigDecimal.ONE).lng(BigDecimal.ONE).build();
        ReflectionTestUtils.setField(store, "id", 20L);
        UserEntity user = mock(UserEntity.class);
        OrderEntity order = OrderEntity.builder().orderKey("k-1").user(user).store(store)
                .menuAmount(20000).deliveryFee(3000).deliveryAddress("안양시")
                .deliveryLat(BigDecimal.ONE).deliveryLng(BigDecimal.ONE).paymentMethod("CARD").build();
        ReflectionTestUtils.setField(order, "id", 10L);
        order.setStatus(status);
        given(orderRepository.findById(10L)).willReturn(Optional.of(order));
        return order;
    }

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("접수하면 ACCEPTED·접수 시각·조리 예상 시간이 저장되고 조리 시간이 담긴 ORDER_ACCEPTED 이벤트가 발행된다")
    void accept() {
        OrderEntity order = order(OWNER_ID, OrderStatus.PENDING);

        changer.accept(OWNER_ID, 10L, 20);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(order.getAcceptedAt()).isNotNull();
        assertThat(order.getCookingMinutes()).isEqualTo(20);   // 새로고침해도 유지되도록 저장 (DUDU-86)
        ArgumentCaptor<OrderEvent> captor = ArgumentCaptor.forClass(OrderEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(OrderEventType.ORDER_ACCEPTED);
        assertThat(captor.getValue().payload()).containsEntry("cookingMinutes", 20);
    }

    @Test
    @DisplayName("접수 이벤트에 품목(메뉴 번호·개수)이 담기고, 메뉴가 지워진 품목은 빠진다 (재고 차감용)")
    void accept_itemsInPayload() {
        OrderEntity order = order(OWNER_ID, OrderStatus.PENDING);
        MenuEntity menu = mock(MenuEntity.class);
        given(menu.getId()).willReturn(32944L);
        OrderItemEntity item = OrderItemEntity.builder().order(order).menu(menu).menuName("떡볶이").unitPrice(5000).quantity(2).build();
        OrderItemEntity deletedMenuItem = OrderItemEntity.builder().order(order).menu(null).menuName("없어진 메뉴").unitPrice(1000).quantity(1).build();
        given(orderItemRepository.findByOrderId(10L)).willReturn(List.of(item, deletedMenuItem));

        changer.accept(OWNER_ID, 10L, 20);

        ArgumentCaptor<OrderEvent> captor = ArgumentCaptor.forClass(OrderEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().payload().get("items"))
                .isEqualTo(List.of(Map.of("menuId", 32944L, "quantity", 2)));
    }

    @Test
    @DisplayName("거절하면 사유·시각이 저장되고, 품절 메뉴를 넘기면 품절 처리도 한다")
    void reject() {
        OrderEntity order = order(OWNER_ID, OrderStatus.PENDING);

        changer.reject(OWNER_ID, 10L, "재료 소진", List.of(101L));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getCancelReason()).isEqualTo("재료 소진");
        assertThat(order.getCanceledAt()).isNotNull();
        verify(menuService).changeSoldOut(eq(OWNER_ID), eq(101L), any());
        verify(eventPublisher).publishEvent(any(OrderEvent.class));
    }

    @Test
    @DisplayName("접수 대기에서 바로 조리 완료처럼 단계를 건너뛰면 409")
    void cookedFromPending_conflict() {
        order(OWNER_ID, OrderStatus.PENDING);

        assertError(() -> changer.cooked(OWNER_ID, 10L), OwnerErrorCode.ORDER_INVALID_TRANSITION);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("고객이 이미 취소한 주문은 접수할 수 없다 (409)")
    void acceptCanceled_conflict() {
        order(OWNER_ID, OrderStatus.CANCELED);

        assertError(() -> changer.accept(OWNER_ID, 10L, 15), OwnerErrorCode.ORDER_INVALID_TRANSITION);
    }

    @Test
    @DisplayName("접수한 주문은 조리 완료로 바꿀 수 있다")
    void cookedFromAccepted() {
        OrderEntity order = order(OWNER_ID, OrderStatus.ACCEPTED);

        changer.cooked(OWNER_ID, 10L);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.COOKED);
        assertThat(order.getCookedAt()).isNotNull();
    }

    @Test
    @DisplayName("다른 가게 주문은 403, 없는 주문은 404")
    void ownership() {
        order(2L, OrderStatus.PENDING);
        assertError(() -> changer.accept(OWNER_ID, 10L, 15), OwnerErrorCode.ORDER_NOT_OWNER);

        given(orderRepository.findById(99L)).willReturn(Optional.empty());
        assertError(() -> changer.accept(OWNER_ID, 99L, 15), OwnerErrorCode.ORDER_NOT_FOUND);
    }

    @Test
    @DisplayName("자동 접수는 소유자 검사 없이 접수하고 접수 기록을 AUTO 로 남긴다 (DUDU-119)")
    void autoAccept() {
        OrderEntity order = order(OWNER_ID, OrderStatus.PENDING);
        given(simulationSpeed.speed()).willReturn(1.0);

        changer.autoAccept(10L, 30);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(order.getCookingMinutes()).isEqualTo(30);
        verify(cookingRecordWriter).recordAccept(eq(10L), eq(20L), eq(CookingAcceptKind.AUTO), eq(30), eq(1.0), any());
    }

    @Test
    @DisplayName("바쁨 모드 자동 거절: 사유와 함께 REJECTED + ORDER_REJECTED 이벤트, 이미 처리된 주문은 409 (DUDU-119)")
    void autoReject() {
        OrderEntity order = order(OWNER_ID, OrderStatus.PENDING);

        changer.autoReject(10L, "주문이 많아 지금은 접수할 수 없어요");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getCancelReason()).isEqualTo("주문이 많아 지금은 접수할 수 없어요");
        ArgumentCaptor<OrderEvent> event = ArgumentCaptor.forClass(OrderEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().eventType()).isEqualTo(OrderEventType.ORDER_REJECTED);

        assertError(() -> changer.autoReject(10L, "x"), OwnerErrorCode.ORDER_INVALID_TRANSITION);
    }

    @Test
    @DisplayName("자동 처리 멈춤: 내 가게 접수 대기 주문만, 예측 기록에 멈춘 시각을 남긴다 (DUDU-119)")
    void holdAuto() {
        order(OWNER_ID, OrderStatus.PENDING);
        changer.holdAuto(OWNER_ID, 10L);
        verify(cookingRecordWriter).holdAuto(eq(10L), any());

        assertError(() -> changer.holdAuto(2L, 10L), OwnerErrorCode.ORDER_NOT_OWNER);
    }
}
