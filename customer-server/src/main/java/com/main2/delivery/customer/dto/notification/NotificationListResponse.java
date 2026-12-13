package com.main2.delivery.customer.dto.notification;

import java.util.List;

import lombok.Getter;

@Getter
public class NotificationListResponse {

    private long unreadCount;      // 안 읽은 알림 개수
    private List<NotificationResponse> notifications;
    private int page;
    private int size;
    private boolean hasNext;       // 앱 무한 스크롤용

    public NotificationListResponse(long unreadCount, List<NotificationResponse> notifications,
                                    int page, int size, boolean hasNext) {
        this.unreadCount = unreadCount;
        this.notifications = notifications;
        this.page = page;
        this.size = size;
        this.hasNext = hasNext;
    }
}