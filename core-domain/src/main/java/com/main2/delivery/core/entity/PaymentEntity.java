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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 결제 (주문 1건 = 결제 1건). 토스페이먼츠 승인 검증에 필요한 값 보관 (DUDU-71)
@Entity
@Table(name = "payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private OrderEntity order;

    // 토스에 보내는 주문번호 (서버가 생성, 승인 요청이 오면 이걸로 결제를 찾음)
    @Column(name = "pg_order_id", nullable = false, unique = true, length = 64)
    private String pgOrderId;

    // 토스 결제 키 (결제창 인증 후 받음 → 승인 전에는 null)
    @Column(name = "payment_key", unique = true, length = 200)
    private String paymentKey;

    // 결제해야 할 금액. 결제창 열 때 서버가 계산해서 고정 → 승인 요청 금액과 비교하는 기준
    @Column(nullable = false)
    private int amount;

    // 남은 결제 금액 (환불할 수 있는 금액). 부분 환불마다 줄어듦
    @Column(name = "balance_amount", nullable = false)
    private int balanceAmount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.READY;

    @Column(length = 20)
    private String method;          // 결제수단 (토스 응답)

    // 승인 API 멱등키. 타임아웃으로 다시 보낼 때 같은 값을 써야 해서 저장
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "fail_code", length = 50)
    private String failCode;

    @Column(name = "fail_message", length = 255)
    private String failMessage;

    // 마지막 토스 응답 원문 (분쟁·대사·디버깅용, 읽기만 함)
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "pg_response", columnDefinition = "TEXT")
    private String pgResponse;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    // 생성은 빌더로만. 상태는 READY, 남은 금액은 결제 금액과 같게 시작
    @Builder
    private PaymentEntity(
            OrderEntity order,
            String pgOrderId,
            int amount,
            String idempotencyKey
    ) {
        this.order = order;
        this.pgOrderId = pgOrderId;
        this.amount = amount;
        this.balanceAmount = amount;
        this.idempotencyKey = idempotencyKey;
    }

    // [1] 승인 성공 기록 (토스 응답 검증이 끝난 뒤에만 호출)
    public void approve(String paymentKey, String method, LocalDateTime approvedAt, String pgResponse) {
        this.paymentKey = paymentKey;
        this.method = method;
        this.approvedAt = approvedAt;
        this.pgResponse = pgResponse;
        this.status = PaymentStatus.DONE;
        this.failCode = null;
        this.failMessage = null;
    }

    // [2] 승인 실패 기록 (주문은 결제대기 그대로라 다시 결제할 수 있음)
    public void fail(String failCode, String failMessage, String pgResponse) {
        this.failCode = failCode;
        this.failMessage = failMessage;
        this.pgResponse = pgResponse;
        this.status = PaymentStatus.FAILED;
    }

    // [3] 환불 후 상태 맞추기: 남은 금액이 0이면 전액 취소, 아니면 부분 취소
    public void updateCancelStatus() {
        this.status = (this.balanceAmount == 0) ? PaymentStatus.CANCELED : PaymentStatus.PARTIAL_CANCELED;
    }
}