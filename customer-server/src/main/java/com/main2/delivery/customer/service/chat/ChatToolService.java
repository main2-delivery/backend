package com.main2.delivery.customer.service.chat;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.dto.chat.AgentOrder;
import com.main2.delivery.customer.dto.coupon.MyCouponResponse;
import com.main2.delivery.customer.dto.me.NotificationSettingResponse;
import com.main2.delivery.customer.dto.order.OrderSummaryResponse;
import com.main2.delivery.customer.dto.payment.PaymentDetailResponse;
import com.main2.delivery.customer.repository.order.OrderItemRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.tracking.RobotLocationCache;
import com.main2.delivery.customer.repository.tracking.TrackingRedisRepository;
import com.main2.delivery.customer.service.coupon.CouponQueryService;
import com.main2.delivery.customer.service.me.NotificationSettingService;
import com.main2.delivery.customer.service.payment.PaymentQueryService;

import lombok.RequiredArgsConstructor;

// 상담 에이전트의 "읽기 도구"가 부르는 조회 (ml-python → /internal/chat)
// 새 조회 로직은 만들지 않고, 앱 화면이 쓰는 기존 서비스를 그대로 부름
// userId 는 ml-python 이 넘기지만, 그 값은 처음에 스프링이 로그인 토큰에서 꺼내 보낸 것 (LLM 이 고르는 값 아님)
@Service
@RequiredArgsConstructor
public class ChatToolService {

    // 상담에서 보여 줄 주문 상태 (결제 대기·결제 만료는 고객 내역에도 안 보여서 제외)
    private static final Set<OrderStatus> VISIBLE = EnumSet.of(
            OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED,
            OrderStatus.DELIVERING, OrderStatus.DELIVERED, OrderStatus.REJECTED, OrderStatus.CANCELED);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final TrackingRedisRepository trackingRedisRepository;
    private final RobotLocationCache robotLocationCache;
    private final PaymentQueryService paymentQueryService;
    private final CouponQueryService couponQueryService;
    private final NotificationSettingService notificationSettingService;

    // 도구 my_orders: 최근 주문 20개 (끝난 주문도 포함 → "어제 주문 환불됐어요?" 같은 질문에 필요)
    public List<AgentOrder> recentOrders(Long userId) {
        List<OrderEntity> orders = orderRepository.findTop20ByUserIdAndStatusInOrderByIdDesc(userId, VISIBLE);
        if (orders.isEmpty()) {
            return List.of();
        }
        // 메뉴는 IN 쿼리 한 번으로 가져와서 주문별로 묶음 (주문 내역 화면과 같은 방식)
        List<Long> orderIds = orders.stream().map(OrderEntity::getId).toList();
        Map<Long, List<OrderItemEntity>> itemsByOrder = orderItemRepository.findByOrderIdIn(orderIds).stream()
                .collect(Collectors.groupingBy(item -> item.getOrder().getId()));
        return orders.stream()
                .map(order -> toAgentOrder(order, itemsByOrder.getOrDefault(order.getId(), List.of())))
                .toList();
    }

    // 도구 payment_status: 결제·환불 내역 (기존 서비스가 "이 사람 주문인지" 검사함 → 남의 주문이면 404)
    public PaymentDetailResponse payment(Long userId, Long orderId) {
        return paymentQueryService.getPayment(userId, orderId);
    }

    // 도구 my_coupons: 내 쿠폰함 (쓸 수 있는 것 먼저, usable 로 바로 판단)
    public List<MyCouponResponse> coupons(Long userId) {
        return couponQueryService.myCoupons(userId);
    }

    // 도구 notification_settings: 지금 알림 설정 (바꾸기 제안 전에 현재 값을 확인)
    public NotificationSettingResponse notificationSettings(Long userId) {
        return notificationSettingService.get(userId);
    }

    // 주문 하나 → 에이전트용 요약 (추적 화면과 같은 값 + 금액 + 취소 가능 여부)
    private AgentOrder toAgentOrder(OrderEntity order, List<OrderItemEntity> items) {
        RobotLocation robot = robotLocationCache.find(order.getId());
        Integer remainingMinutes = robot == null ? null
                : (int) Math.ceil(robot.remainingSeconds() / 60.0);   // 초 → 분 (올림)
        return new AgentOrder(
                order.getId(),
                order.getStore().getStoreName(),
                OrderSummaryResponse.summary(items),
                items.stream().map(OrderItemEntity::getMenuName).toList(),
                order.getStatus().name(),
                order.getCreatedAt(),
                trackingRedisRepository.findEstimatedReadyAt(order.getId()),
                remainingMinutes,
                order.getTotalPrice(),
                order.getStatus() == OrderStatus.PENDING);   // OrderCanceler 와 같은 기준
    }
}
