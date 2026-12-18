package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.NotificationEntity;
import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.customer.dto.notification.NotificationListResponse;
import com.main2.delivery.customer.dto.notification.NotificationResponse;
import com.main2.delivery.customer.repository.notification.NotificationRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final OrderRepository orderRepository;
    // 주문이 없는 알림(리뷰 요청·쿠폰·타임딜)은 고객 번호로 바로 저장하려고 주입
    private final UserRepository userRepository;

    // [1] 주문 이벤트로 알림 저장 → 저장한 알림 (알림을 보낼 상태가 아니면 null)
    @Transactional
    public NotificationEntity createFromEvent(OrderEvent event, Integer cookingMinutes, String reason) {
        String title = makeTitle(event.status());
        if (title == null) {
            return null;
        }

        // 주문에서 받는 사람(고객)과 가게 이름을 꺼냄
        OrderEntity order = orderRepository.findById(event.orderId())
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "주문 없음"));
        String storeName = order.getStore().getStoreName();

        NotificationEntity notification = NotificationEntity.builder()
                .user(order.getUser())
                .order(order)
                .eventId(event.eventId())
                .status(event.status())
                .title(title)
                .body(makeBody(event.status(), storeName, cookingMinutes, reason))
                .build();
        return notificationRepository.save(notification);
    }

    // [2] 내 알림 목록 (최신순) + 안 읽은 개수
    @Transactional(readOnly = true)
    public NotificationListResponse findMyNotifications(Long userId, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "page는 0 이상, size는 1~50");
        }
        Page<NotificationEntity> result =
                notificationRepository.findByUserIdOrderByIdDesc(userId, PageRequest.of(page, size));

        List<NotificationResponse> notifications = new ArrayList<>();
        for (NotificationEntity entity : result.getContent()) {
            notifications.add(new NotificationResponse(entity));
        }
        long unreadCount = notificationRepository.countByUserIdAndReadFalse(userId);
        return new NotificationListResponse(unreadCount, notifications,
                result.getNumber(), result.getSize(), result.hasNext());
    }

    // [3] 읽음 처리 (남의 알림은 404)
    @Transactional
    public void markAsRead(Long userId, Long notificationId) {
        NotificationEntity notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "알림 없음"));
        notification.setRead(true);
    }

    // [4] 주문 상태가 아닌 알림 저장 (리뷰 요청·쿠폰·타임딜) → 실제로 저장한 고객 번호
    // eventId = eventPrefix + ":" + 고객 번호. 이미 있으면 그 사람은 건너뜀 (같은 알림 두 번 방지)
    @Transactional
    public List<Long> saveForUsers(NotificationType type, Long targetId, List<Long> userIds,
                                   String eventPrefix, String title, String body) {
        List<Long> saved = new ArrayList<>();
        List<NotificationEntity> entities = new ArrayList<>();
        for (Long userId : userIds) {
            String eventId = eventPrefix + ":" + userId;
            if (notificationRepository.existsByEventId(eventId)) {
                continue;
            }
            entities.add(NotificationEntity.builder()
                    .user(userRepository.getReferenceById(userId))   // 고객 줄은 안 읽고 번호만 씀
                    .type(type)
                    .targetId(targetId)
                    .eventId(eventId)
                    .title(title)
                    .body(body)
                    .build());
            saved.add(userId);
        }
        notificationRepository.saveAll(entities);
        return saved;
    }

    // 알림 제목 (null이면 알림을 만들지 않는 상태)
    private String makeTitle(OrderStatus status) {
        switch (status) {
            case ACCEPTED:
                return "주문이 접수됐어요";
            case REJECTED:
                return "주문이 거절됐어요";
            case COOKED:
                return "음식이 다 됐어요";
            case DELIVERING:
                return "배달을 시작했어요";
            case DELIVERED:
                return "배달이 완료됐어요";
            default:
                return null;
        }
    }

    // 알림 내용
    private String makeBody(OrderStatus status, String storeName, Integer cookingMinutes, String reason) {
        switch (status) {
            case ACCEPTED:
                if (cookingMinutes != null) {
                    return storeName + " · 약 " + cookingMinutes + "분 뒤 조리 완료";
                }
                return storeName + "에서 음식을 준비하고 있어요";
            case REJECTED:
                if (reason != null && !reason.isBlank()) {
                    return storeName + " · 사유: " + reason;
                }
                return storeName + "에서 주문을 받을 수 없어요";
            case COOKED:
                return storeName + " · 곧 배달을 시작해요";
            case DELIVERING:
                return storeName + " · 배달을 시작했어요";
            case DELIVERED:
                return storeName + " · 배달이 완료됐어요";
            default:
                return "";
        }
    }
}