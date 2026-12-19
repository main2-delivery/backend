package com.main2.delivery.customer.service.notification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 배달 완료 30분 뒤 리뷰 요청 알림
// 1분마다 "배달 완료 30~40분 전" 주문을 찾아서, 리뷰를 아직 안 쓴 고객에게 알림센터 저장 + 푸시
// 같은 주문은 eventId(REVIEW:주문번호:고객번호)로 한 번만 (서버 여러 대여도 DB UNIQUE가 막음)
// 밤(21~08시)에는 PushPolicy가 푸시만 막고, 알림센터에는 남김
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewRequestScheduler {

    private static final int AFTER_MINUTES = 30;    // 배달 완료 후 몇 분 뒤에 보낼지
    private static final int WINDOW_MINUTES = 10;   // 서버가 잠깐 꺼져 있어도 놓치지 않게 10분 폭으로 찾음

    private final OrderRepository orderRepository;
    private final ReviewRepository reviewRepository;
    private final NotificationService notificationService;
    private final PushService pushService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void sendReviewRequests() {
        // 배달 완료 시각(completed_at)은 배달 서버가 LocalDateTime.now()로 넣어서 같은 기준으로 비교
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime to = now.minusMinutes(AFTER_MINUTES);
        LocalDateTime from = to.minusMinutes(WINDOW_MINUTES);

        List<OrderEntity> orders = orderRepository.findByStatusAndCompletedAtBetween(OrderStatus.DELIVERED, from, to);
        for (OrderEntity order : orders) {
            try {
                sendOne(order);
            } catch (Exception e) {
                // 다른 서버가 먼저 저장했거나(UNIQUE) 푸시 실패 → 이 주문만 넘어감
                log.warn("리뷰 요청 알림 실패 orderId={}", order.getId(), e);
            }
        }
    }

    // 주문 하나: 리뷰를 아직 안 썼으면 알림 저장 → 저장했으면 푸시
    private void sendOne(OrderEntity order) {
        if (reviewRepository.existsByOrderId(order.getId())) {
            return;
        }
        Long userId = order.getUser().getId();
        List<Long> userIds = new ArrayList<>();
        userIds.add(userId);

        String title = "리뷰를 남겨 주세요";
        String body = order.getStore().getStoreName() + " 음식은 어떠셨나요?";
        List<Long> saved = notificationService.saveForUsers(NotificationType.REVIEW, order.getId(), userIds,
                "REVIEW:" + order.getId(), title, body);
        if (saved.isEmpty()) {
            return;   // 이미 보낸 주문
        }
        pushService.send(NotificationType.REVIEW, order.getId(), saved, title, body);
    }
}
