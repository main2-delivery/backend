package com.main2.delivery.customer.service.chat;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.customer.dto.chat.ChatAction;
import com.main2.delivery.customer.dto.me.NotificationSettingRequest;
import com.main2.delivery.customer.dto.me.NotificationSettingResponse;
import com.main2.delivery.customer.dto.order.OrderCancelRequest;
import com.main2.delivery.customer.dto.order.OrderSummaryResponse;
import com.main2.delivery.customer.repository.order.OrderItemRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.service.me.NotificationSettingService;
import com.main2.delivery.customer.service.order.OrderService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 상담 에이전트가 제안한 확인 버튼을 서버가 검사하고, 고객이 누르면 실행
// [1] validate : 에이전트 답을 받았을 때 → 이 사람 주문인지·지금 가능한지 다시 확인 (LLM 을 그대로 믿지 않음)
// [2] execute  : 고객이 버튼을 눌렀을 때 → 한 번 더 확인하고 기존 서비스로 실행 (취소 로직·알림 설정 로직은 새로 안 만듦)
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatActionService {

    // 바꿀 수 있는 알림 설정 → 버튼에 쓸 이름
    private static final Map<String, String> SETTINGS = Map.of(
            "orderPush", "주문·배달 알림",
            "reviewPush", "리뷰 작성 요청 알림",
            "marketingPush", "혜택·광고 알림",
            "nightPush", "야간 혜택 알림");

    private static final String CANCEL_REASON = "AI 상담에서 고객 요청";

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderService orderService;
    private final NotificationSettingService notificationSettingService;

    // [1] 쓸 수 있는 버튼이면 서버가 다시 만든 버튼, 아니면 null (버튼 없이 답만 보여 줌)
    public ChatAction validate(Long userId, ChatAction action) {
        if (action == null || action.type() == null) {
            return null;
        }
        try {
            if (ChatAction.CANCEL_ORDER.equals(action.type())) {
                // 버튼 글자에 가게 이름·메뉴·금액을 넣음 → 고객이 "어느 주문을 취소하는지" 눈으로 확인 (LLM 이 다른 주문을 골라도 드러남)
                return pendingOrder(userId, action.orderId())
                        .map(order -> new ChatAction(ChatAction.CANCEL_ORDER, cancelLabel(order), order.getId(), null, null, false))
                        .orElse(null);
            }
            if (ChatAction.UPDATE_NOTIFICATION.equals(action.type())) {
                return changeable(userId, action.setting(), action.enabled())
                        ? new ChatAction(ChatAction.UPDATE_NOTIFICATION, label(action.setting(), action.enabled()),
                                null, action.setting(), action.enabled(), false)
                        : null;
            }
        } catch (RuntimeException e) {
            log.warn("상담 버튼 검사 실패 userId={} action={} : {}", userId, action, e.getMessage());
        }
        log.info("상담 버튼 버림 userId={} action={}", userId, action);
        return null;
    }

    // [2] 실행하고 결과 문장을 돌려줌 (실패해도 예외 대신 안내 문장)
    public String execute(Long userId, ChatAction action) {
        try {
            if (ChatAction.CANCEL_ORDER.equals(action.type())) {
                if (!cancelable(userId, action.orderId())) {
                    return "이 주문은 이미 조리 중이라 취소할 수 없습니다. 자세한 내용은 가게에 문의해 주세요.";
                }
                OrderCancelRequest req = new OrderCancelRequest();
                req.setReason(CANCEL_REASON);
                orderService.cancelOrder(userId, action.orderId(), req);   // 기존 취소 (환불·타임딜 수량 복구까지 그대로)
                return "주문이 취소되었습니다. 결제하신 금액은 환불될 예정입니다.";
            }
            if (ChatAction.UPDATE_NOTIFICATION.equals(action.type())) {
                if (!changeable(userId, action.setting(), action.enabled())) {
                    return SETTINGS.getOrDefault(action.setting(), "알림") + "은 이미 그렇게 설정되어 있어요.";
                }
                notificationSettingService.update(userId, request(action.setting(), action.enabled()));   // 기존 설정 변경
                return SETTINGS.get(action.setting()) + "을 " + (action.enabled() ? "켰어요." : "껐어요.");
            }
        } catch (BusinessException e) {   // 점주 접수와 동시에 눌렀을 때(409) 등
            log.info("상담 버튼 실행 거절 userId={} action={} : {}", userId, action, e.getMessage());
            return "지금은 처리할 수 없어요. " + e.getMessage();
        }
        return "지금은 처리할 수 없어요.";
    }

    // 이 사람 주문이고 접수 대기(PENDING)인지 (OrderCanceler 와 같은 기준)
    private boolean cancelable(Long userId, Long orderId) {
        return pendingOrder(userId, orderId).isPresent();
    }

    // 이 사람의 접수 대기 주문 (가게 포함). 아니면 비어 있음
    private Optional<OrderEntity> pendingOrder(Long userId, Long orderId) {
        if (orderId == null) {
            return Optional.empty();
        }
        return orderRepository.findWithStoreByIdAndUserId(orderId, userId)
                .filter(order -> order.getStatus() == OrderStatus.PENDING);
    }

    // "BBQ치킨 패밀리타운점 황금올리브 외 1개 21,000원 주문 취소하기" (앱은 확인 창에 이 글자를 보여 줌)
    private String cancelLabel(OrderEntity order) {
        String menu = OrderSummaryResponse.summary(orderItemRepository.findByOrderId(order.getId()));
        return order.getStore().getStoreName() + " " + (menu.isEmpty() ? "" : menu + " ") + String.format("%,d", order.getTotalPrice()) + "원 주문 취소하기";
    }

    // 아는 설정 이름이고, 지금 값과 다르게 바꾸는 건지
    private boolean changeable(Long userId, String setting, Boolean enabled) {
        if (setting == null || enabled == null || !SETTINGS.containsKey(setting)) {
            return false;
        }
        return current(notificationSettingService.get(userId), setting) != enabled;
    }

    private boolean current(NotificationSettingResponse now, String setting) {
        return switch (setting) {
            case "orderPush" -> now.isOrderPush();
            case "reviewPush" -> now.isReviewPush();
            case "marketingPush" -> now.isMarketingPush();
            default -> now.isNightPush();
        };
    }

    private NotificationSettingRequest request(String setting, boolean enabled) {
        NotificationSettingRequest req = new NotificationSettingRequest();   // 바꿀 항목만 넣음 (나머지 null = 그대로)
        switch (setting) {
            case "orderPush" -> req.setOrderPush(enabled);
            case "reviewPush" -> req.setReviewPush(enabled);
            case "marketingPush" -> req.setMarketingPush(enabled);
            default -> req.setNightPush(enabled);
        }
        return req;
    }

    private String label(String setting, boolean enabled) {
        return SETTINGS.get(setting) + (enabled ? " 켜기" : " 끄기");
    }
}
