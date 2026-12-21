package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.dto.order.OrderAcceptRequestDto;
import com.main2.delivery.owner.dto.order.OrderRejectRequestDto;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OwnerOrderService {

    private static final Set<OrderStatus> ACTIVE =
            EnumSet.of(OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED);

    // 조리 예상 시간 허용 범위 (DUDU-86, V11 의 DB CHECK 와 같은 값)
    private static final int MIN_COOKING_MINUTES = 5;
    private static final int MAX_COOKING_MINUTES = 120;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;
    private final OwnerOrderChanger ownerOrderChanger;
    private final OrderSseService orderSseService;
    private final SimulationSpeed simulationSpeed;

    // 1. 진행 중 주문 (화면을 새로 열거나 SSE 가 다시 붙었을 때)
    @Transactional(readOnly = true)
    public List<OwnerOrderResponseDto> getActiveOrders(Long ownerId, Long storeId) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        List<OrderEntity> orders = orderRepository.findByStoreIdAndStatusInOrderByIdAsc(storeId, ACTIVE);
        return toResponses(orders);
    }

    // 2. 실시간 구독 (연결 직후 진행 중 주문을 같이 보냄)
    // 같은 클래스의 getActiveOrders 를 안에서 부르면 그쪽 @Transactional 이 적용되지 않으므로 여기에 직접 붙인다
    // (주문서에 주문자 표시명을 넣으면서 order.getUser() 를 읽게 됨 → 트랜잭션 밖이면 LazyInitializationException, DUDU-96)
    @Transactional(readOnly = true)
    public SseEmitter subscribe(Long ownerId, Long storeId) {
        List<OwnerOrderResponseDto> activeOrders = getActiveOrders(ownerId, storeId);
        return orderSseService.subscribe(storeId, activeOrders);
    }

    // 3. 접수
    public OrderStatusResponseDto accept(Long ownerId, Long orderId, OrderAcceptRequestDto request) {
        Integer minutes = request == null ? null : request.getCookingMinutes();

        // 조리 예상 시간 검사: 없거나 5~120분 밖이면 400 (DUDU-86). null 검사를 먼저 해야 비교에서 NPE 가 안 남
        if (minutes == null || minutes < MIN_COOKING_MINUTES || minutes >
            MAX_COOKING_MINUTES){
                throw new BusinessException(OwnerErrorCode.ORDER_INVALID_COOKING_MINUTES);
            }


        try {
            return OrderStatusResponseDto.from(ownerOrderChanger.accept(ownerId, orderId, minutes), minutes,
                    simulationSpeed.speed());
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new BusinessException(OwnerErrorCode.ORDER_CONCURRENT_UPDATE);
        }
    }

    // 4. 거절
    public OrderStatusResponseDto reject(Long ownerId, Long orderId, OrderRejectRequestDto request) {
        String reason = request == null || request.getReason() == null ? "" : request.getReason().trim();
        if (reason.isEmpty() || reason.length() > 255) {
            throw new BusinessException(OwnerErrorCode.ORDER_INVALID_REJECT_REASON);
        }
        try {
            return OrderStatusResponseDto.from(ownerOrderChanger.reject(ownerId, orderId, reason, request.getSoldoutMenuIds()), null);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new BusinessException(OwnerErrorCode.ORDER_CONCURRENT_UPDATE);
        }
    }

    // 5. 조리 완료
    public OrderStatusResponseDto cooked(Long ownerId, Long orderId) {
        try {
            return OrderStatusResponseDto.from(ownerOrderChanger.cooked(ownerId, orderId), null);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new BusinessException(OwnerErrorCode.ORDER_CONCURRENT_UPDATE);
        }
    }

    // 6. 주문서 한 장 (새 주문 알림을 받았을 때 SSE 로 보낼 내용)
    @Transactional(readOnly = true)
    public OwnerOrderResponseDto getOrderCard(Long orderId) {
        OrderEntity order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            return null;
        }
        return OwnerOrderResponseDto.from(order, orderItemRepository.findByOrderId(orderId), simulationSpeed.speed());
    }

    // 주문들의 메뉴를 IN 쿼리 한 번으로 가져와 주문별로 묶는다 (N+1 방지)
    private List<OwnerOrderResponseDto> toResponses(List<OrderEntity> orders) {
        List<Long> orderIds = new ArrayList<>();
        orders.forEach(order -> orderIds.add(order.getId()));
        Map<Long, List<OrderItemEntity>> itemsByOrder = new HashMap<>();
        if (!orderIds.isEmpty()) {
            orderItemRepository.findByOrderIdIn(orderIds).forEach(item ->
                    itemsByOrder.computeIfAbsent(item.getOrder().getId(), key -> new ArrayList<>()).add(item));
        }
        double speed = simulationSpeed.speed();   // 시연 배속 (DUDU-58). 목록 안에서 같은 값을 쓰게 한 번만 읽음
        List<OwnerOrderResponseDto> result = new ArrayList<>();
        orders.forEach(order -> result.add(OwnerOrderResponseDto.from(order, itemsByOrder.getOrDefault(order.getId(), List.of()), speed)));
        return result;
    }
}
