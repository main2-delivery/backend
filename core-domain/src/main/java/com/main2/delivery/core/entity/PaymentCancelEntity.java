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
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 환불 1번 = 1행 (전액·부분 환불이 여러 번 생길 수 있어서 결제와 분리)
@Entity
@Table(name = "payment_cancel")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentCancelEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "cancel_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id", nullable = false)
    private PaymentEntity payment;

    @Column(name = "cancel_amount", nullable = false)
    private int cancelAmount;       // 이번에 환불한 금액

    @Column(name = "cancel_reason", nullable = false, length = 255)
    private String cancelReason;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private PaymentCancelStatus status = PaymentCancelStatus.REQUESTED;

    // 환불 API 멱등키 (타임아웃 후 다시 보내도 두 번 환불되지 않게)
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 64)
    private String idempotencyKey;

    @Column(name = "transaction_key", length = 100)
    private String transactionKey;  // 토스 취소 거래 키 (응답)

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "pg_response", columnDefinition = "TEXT")
    private String pgResponse;

    @Column(name = "canceled_at")
    private LocalDateTime canceledAt;

    @Builder
    private PaymentCancelEntity(
            PaymentEntity payment,
            int cancelAmount,
            String cancelReason,
            String idempotencyKey
    ) {
        this.payment = payment;
        this.cancelAmount = cancelAmount;
        this.cancelReason = cancelReason;
        this.idempotencyKey = idempotencyKey;
    }

    // [1] 환불 성공
    public void done(String transactionKey, LocalDateTime canceledAt, String pgResponse) {
        this.transactionKey = transactionKey;
        this.canceledAt = canceledAt;
        this.pgResponse = pgResponse;
        this.status = PaymentCancelStatus.DONE;
    }

    // [2] 환불 실패 (재시도 대상)
    public void fail(String pgResponse) {
        this.pgResponse = pgResponse;
        this.status = PaymentCancelStatus.FAILED;
    }
}