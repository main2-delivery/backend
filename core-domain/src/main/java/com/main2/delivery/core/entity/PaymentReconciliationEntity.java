package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 결제 대사에서 찾은 불일치 1건 (발견 → 확인 → 해결 추적)
// 기록용이라 결제·주문은 연관관계 대신 id만 저장
@Entity
@Table(name = "payment_reconciliation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentReconciliationEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "reconciliation_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private ReconciliationType type;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 255)
    private String detail;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ReconciliationStatus status = ReconciliationStatus.OPEN;

    @Column(length = 255)
    private String note;

    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;

    @Column(name = "last_seen_at", nullable = false)
    private LocalDateTime lastSeenAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "open_key", length = 60)
    private String openKey;

    @Builder
    private PaymentReconciliationEntity(ReconciliationType type, Long paymentId, Long orderId,
                                        String detail, LocalDateTime detectedAt) {
        this.type = type;
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.detail = detail;
        this.detectedAt = detectedAt;
        this.lastSeenAt = detectedAt;
        this.openKey = openKey(type, paymentId);
    }

    // 같은 불일치인지 판단하는 키 (같은 결제의 같은 종류)
    public static String openKey(ReconciliationType type, Long paymentId) {
        return type.name() + ":" + paymentId;
    }

    // [1] 다시 발견: 마지막 발견 시각과 상태만 갱신
    public void seenAgain(String detail, LocalDateTime now) {
        this.detail = detail;
        this.lastSeenAt = now;
    }

    // [2] 사람이 확인 (해결은 아님: 다음 대사에서 안 나와야 RESOLVED)
    public void acknowledge(String note) {
        this.status = ReconciliationStatus.ACKNOWLEDGED;
        this.note = note;
    }

    // [3] 더 이상 안 나옴 → 해결. open_key를 비워서 같은 불일치가 다시 생기면 새 행으로
    public void resolve(LocalDateTime now) {
        this.status = ReconciliationStatus.RESOLVED;
        this.resolvedAt = now;
        this.openKey = null;
    }
}