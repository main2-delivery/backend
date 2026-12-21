package com.main2.delivery.customer.dto.notification;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.NotificationEntity;

import lombok.Getter;

@Getter
public class NotificationResponse {

    private Long notificationId;
    private String type;           // ORDER / REVIEW / COUPON / TIMEDEAL (앱이 이걸 보고 이동할 화면을 고름)
    private Long targetId;         // 이동할 대상 번호 (주문·쿠폰 이벤트·타임딜 번호)
    private Long orderId;          // 주문 알림만 (그 외는 null). 예전 앱 호환용
    private String status;         // 주문 알림만 (그 외는 null)
    private String title;
    private String body;
    private boolean read;
    private LocalDateTime createdAt;

    public NotificationResponse(NotificationEntity entity) {
        this.notificationId = entity.getId();
        this.type = entity.getType().name();
        this.targetId = entity.getTargetId();
        this.orderId = (entity.getOrder() != null) ? entity.getOrder().getId() : null;
        this.status = (entity.getStatus() != null) ? entity.getStatus().name() : null;
        this.title = entity.getTitle();
        this.body = entity.getBody();
        this.read = entity.isRead();
        this.createdAt = entity.getCreatedAt();
    }
}
