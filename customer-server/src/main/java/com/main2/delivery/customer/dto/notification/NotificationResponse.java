package com.main2.delivery.customer.dto.notification;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.NotificationEntity;

import lombok.Getter;

@Getter
public class NotificationResponse {

    private Long notificationId;
    private Long orderId;          // 누르면 이 주문 추적 화면으로 이동
    private String status;
    private String title;
    private String body;
    private boolean read;
    private LocalDateTime createdAt;

    public NotificationResponse(NotificationEntity entity) {
        this.notificationId = entity.getId();
        this.orderId = entity.getOrder().getId();
        this.status = entity.getStatus().name();
        this.title = entity.getTitle();
        this.body = entity.getBody();
        this.read = entity.isRead();
        this.createdAt = entity.getCreatedAt();
    }
}