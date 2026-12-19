package com.main2.delivery.core.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배달 완료 주문 정산 1건 (DUDU-114, V21)
// 그때 적용한 요율·금액을 박제하는 기록이라 수정 메서드가 없음 (updated_at 도 없어 BaseTimeEntity 를 쓰지 않음)
// 기록용이라 주문·가게는 연관관계 대신 id만 저장 (PaymentReconciliationEntity 와 같은 방식)
@Entity
@Table(name = "order_settlement")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class OrderSettlementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "settlement_id")
    private Long id;

    @Column(name = "order_id", nullable = false, unique = true)
    private Long orderId;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "menu_amount", nullable = false)
    private int menuAmount;

    @Column(name = "owner_discount", nullable = false)
    private int ownerDiscount;

    // 요율은 소수 4자리까지 정확히 (double 은 0.068 이 0.06799… 로 틀어질 수 있음)
    @Column(name = "commission_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal commissionRate;

    @Column(name = "payment_fee_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal paymentFeeRate;

    @Column(name = "vat_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal vatRate;

    @Column(name = "commission_fee", nullable = false)
    private int commissionFee;

    @Column(name = "payment_fee", nullable = false)
    private int paymentFee;

    @Column(nullable = false)
    private int vat;

    @Column(name = "payout_amount", nullable = false)
    private int payoutAmount;

    @Column(name = "delivered_at", nullable = false)
    private LocalDateTime deliveredAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}