package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 알림센터 목록 한 줄 = 한 건 (주문·리뷰 요청·쿠폰·타임딜)
// 테이블에 updated_at이 없어서 BaseTimeEntity를 상속하지 않음 (찜과 같은 방식)
@Entity
@Table(name = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    // V18: 알림 종류 (기존 주문 알림은 ORDER)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationType type;

    // V18: 누르면 이동할 대상 번호 (주문·쿠폰 이벤트·타임딜 번호)
    @Column(name = "target_id")
    private Long targetId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private OrderEntity order;         // 주문 알림만 (쿠폰·타임딜은 null)

    @Column(name = "event_id", nullable = false, length = 64)
    private String eventId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OrderStatus status;        // 주문 알림만 (그 외는 null)

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 255)
    private String body;

    @Setter
    @Column(name = "is_read", nullable = false)
    private boolean read;              // 읽음 처리만 바뀜

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Builder
    private NotificationEntity(UserEntity user, NotificationType type, Long targetId, OrderEntity order,
                               String eventId, OrderStatus status, String title, String body) {
        this.user = user;
        // 종류를 안 넘기면 주문 알림 (기존 주문 알림 코드는 그대로 동작)
        this.type = (type != null) ? type : NotificationType.ORDER;
        // 대상 번호를 안 넘긴 주문 알림은 주문 번호
        if (targetId == null && order != null) {
            this.targetId = order.getId();
        } else {
            this.targetId = targetId;
        }
        this.order = order;
        this.eventId = eventId;
        this.status = status;
        this.title = title;
        this.body = body;
        this.read = false;
        this.createdAt = LocalDateTime.now();
    }
}