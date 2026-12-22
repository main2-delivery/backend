package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.CookingAcceptKind;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventType;
import com.main2.delivery.owner.dto.menu.MenuFlagRequest;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.kitchen.CookingRecordWriter;
import com.main2.delivery.owner.service.menu.MenuService;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 주문 상태 변경 (트랜잭션 단위). 낙관적 락 예외는 커밋 때 터지므로 바깥(OwnerOrderService)에서 잡는다
@Component
@RequiredArgsConstructor
public class OwnerOrderChanger {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MenuService menuService;
    private final ApplicationEventPublisher eventPublisher;
    private final StoreOwnershipChecker storeOwnershipChecker;
    private final CookingRecordWriter cookingRecordWriter;
    private final SimulationSpeed simulationSpeed;

    // 접수: PENDING → ACCEPTED (점주가 직접)
    @Transactional
    public OrderEntity accept(Long ownerId, Long orderId, int cookingMinutes) {
        return acceptOrder(findMyOrder(ownerId, orderId), cookingMinutes, CookingAcceptKind.MANUAL);
    }

    // 바쁨 모드 자동 접수 (DUDU-119). 점주 요청이 아니라 서버가 부르므로 소유자 검사 없이 주문 번호로 찾음
    @Transactional
    public OrderEntity autoAccept(Long orderId, int cookingMinutes) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.ORDER_NOT_FOUND));
        return acceptOrder(order, cookingMinutes, CookingAcceptKind.AUTO);
    }

    private OrderEntity acceptOrder(OrderEntity order, int cookingMinutes, CookingAcceptKind kind) {
        Long orderId = order.getId();
        requireStatus(order, Set.of(OrderStatus.PENDING));
        order.setStatus(OrderStatus.ACCEPTED);
        order.setAcceptedAt(LocalDateTime.now());

        // 조리 예상 시간 저장 (새로고침해도 유지되게, DUDU-86). 트랜잭션 끝날 때 변경 감지로 UPDATE
        order.setCookingMinutes(cookingMinutes);

        // items: 매장 관리 서버(store-server)가 레시피대로 재고를 빼는 데 씀 (#36). 빼면 재고 차감이 멈추므로 지우지 말 것
        eventPublisher.publishEvent(OrderEvent.of(OrderEventType.ORDER_ACCEPTED, order,
                Map.of("cookingMinutes", cookingMinutes, "items", acceptedItems(orderId))));

        // 조리 시간 학습용 접수 기록 (DUDU-118): 누가 접수했는지·약속 시간·접수 순간 배속
        cookingRecordWriter.recordAccept(orderId, order.getStore().getId(), kind, cookingMinutes,
                simulationSpeed.speed(), order.getAcceptedAt());
        return order;
    }

    // 거절: PENDING → REJECTED (품절 메뉴를 넘기면 같은 트랜잭션에서 품절 처리)
    @Transactional
    public OrderEntity reject(Long ownerId, Long orderId, String reason, List<Long> soldoutMenuIds) {
        OrderEntity order = findMyOrder(ownerId, orderId);
        requireStatus(order, Set.of(OrderStatus.PENDING));   // 품절 처리 전에 먼저 확인
        if (soldoutMenuIds != null) {
            MenuFlagRequest soldOut = new MenuFlagRequest();
            soldOut.setValue(true);
            soldoutMenuIds.forEach(menuId -> menuService.changeSoldOut(ownerId, menuId, soldOut));
        }
        return rejectOrder(order, reason);
    }

    // 바쁨 모드 자동 거절 (주문 폭주, DUDU-119). 서버가 부르므로 소유자 검사 없이 주문 번호로 찾음
    @Transactional
    public OrderEntity autoReject(Long orderId, String reason) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.ORDER_NOT_FOUND));
        return rejectOrder(order, reason);
    }

    private OrderEntity rejectOrder(OrderEntity order, String reason) {
        requireStatus(order, Set.of(OrderStatus.PENDING));
        order.setStatus(OrderStatus.REJECTED);
        order.setCancelReason(reason);
        order.setCanceledAt(LocalDateTime.now());
        eventPublisher.publishEvent(OrderEvent.of(OrderEventType.ORDER_REJECTED, order, Map.of("reason", reason)));
        return order;
    }

    // 자동 처리 멈춤 (DUDU-119). 내 가게의 접수 대기 주문만
    @Transactional
    public void holdAuto(Long ownerId, Long orderId) {
        OrderEntity order = findMyOrder(ownerId, orderId);
        requireStatus(order, Set.of(OrderStatus.PENDING));
        cookingRecordWriter.holdAuto(orderId, LocalDateTime.now());
    }

    // 조리 완료: ACCEPTED·COOKING → COOKED
    @Transactional
    public OrderEntity cooked(Long ownerId, Long orderId) {
        OrderEntity order = findMyOrder(ownerId, orderId);
        requireStatus(order, Set.of(OrderStatus.ACCEPTED, OrderStatus.COOKING));
        order.setStatus(OrderStatus.COOKED);
        order.setCookedAt(LocalDateTime.now());
        eventPublisher.publishEvent(OrderEvent.of(OrderEventType.ORDER_COOKED, order, Map.of()));
        return order;
    }

    // 접수 이벤트에 담을 품목 [{menuId, quantity}]. 메뉴가 지워진 품목(menu = null)은 뺄 재료를 알 수 없어 제외
    private List<Map<String, Object>> acceptedItems(Long orderId) {
        return orderItemRepository.findByOrderId(orderId).stream()
                .filter(item -> item.getMenu() != null)
                .map(item -> Map.<String, Object>of("menuId", item.getMenu().getId(), "quantity", item.getQuantity()))
                .toList();
    }

    // 없는 주문 404, 다른 가게 주문 403
    private OrderEntity findMyOrder(Long ownerId, Long orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.ORDER_NOT_FOUND));
        if (!storeOwnershipChecker.isMine(order.getStore(), ownerId)) {
            throw new BusinessException(OwnerErrorCode.ORDER_NOT_OWNER);
        }
        return order;
    }

    // 허용된 상태에서만 바꿀 수 있다 (단계 건너뛰기·이미 끝난 주문은 409)
    private void requireStatus(OrderEntity order, Set<OrderStatus> allowed) {
        if (!allowed.contains(order.getStatus())) {
            throw new BusinessException(OwnerErrorCode.ORDER_INVALID_TRANSITION);
        }
    }
}
