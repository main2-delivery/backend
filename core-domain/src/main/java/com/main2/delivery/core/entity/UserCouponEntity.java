package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
import lombok.Getter;
import lombok.NoArgsConstructor;

// 고객이 받은 쿠폰 (DUDU-41). 사용·복구는 Repository 의 조건부 UPDATE 로만 (같은 쿠폰을 두 주문에 못 쓰게)
@Entity
@Table(name = "user_coupon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserCouponEntity extends BaseTimeEntity {   // created_at = 발급 시각

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "coupon_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private CouponEventEntity event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private CouponStatus status = CouponStatus.ISSUED;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "used_order_id")
    private Long usedOrderId;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    // 발급: 만료일 = 지금 + 이벤트의 사용 가능 일수
    public static UserCouponEntity issue(CouponEventEntity event, UserEntity user, LocalDateTime now) {
        UserCouponEntity coupon = new UserCouponEntity();
        coupon.event = event;
        coupon.user = user;
        coupon.expiresAt = now.plusDays(event.getValidDays());
        return coupon;
    }

    public boolean isUsable(LocalDateTime now) {
        return status == CouponStatus.ISSUED && now.isBefore(expiresAt);
    }
}