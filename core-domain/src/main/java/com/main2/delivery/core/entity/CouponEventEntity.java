package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 선착순 쿠폰 이벤트 (DUDU-41). 발급 수는 Redis 가 먼저 세고, DB issued_count 는 기준값(동기화용)
@Entity
@Table(name = "coupon_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CouponEventEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "event_id")
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "discount_amount", nullable = false)
    private int discountAmount;

    @Column(name = "min_order_amount", nullable = false)
    private int minOrderAmount;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "issued_count", nullable = false)
    private int issuedCount;

    @Column(name = "valid_days", nullable = false)
    private int validDays;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @Builder
    private CouponEventEntity(String name, int discountAmount, int minOrderAmount, int totalQuantity,
                              int validDays, LocalDateTime startsAt, LocalDateTime endsAt) {
        this.name = name;
        this.discountAmount = discountAmount;
        this.minOrderAmount = minOrderAmount;
        this.totalQuantity = totalQuantity;
        this.validDays = validDays;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    // 지금 발급 가능한 기간인지
    public boolean isOpen(LocalDateTime now) {
        return !now.isBefore(startsAt) && now.isBefore(endsAt);
    }
}