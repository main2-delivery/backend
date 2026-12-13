package com.main2.delivery.customer.dto.payment;

import java.time.LocalDateTime;
import java.util.List;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentCancelStatus;
import com.main2.delivery.core.entity.PaymentEntity;

import lombok.Getter;

// 주문의 결제·환불 내역 (paymentKey·멱등키·토스 원본 응답은 내부용이라 안 내보냄)
@Getter 
public class PaymentDetailResponse {
    private Long orderId;
    private String orderStatus;
    private String paymentStatus;     // DONE, CANCELED, EXPIRED ...
    private int amount;               // 결제 금액
    private int refundedAmount;       // 실제 환불 완료된 금액 (DONE 환불 합계)
    private boolean refundInProgress; // 환불 처리 중 (토스 응답 대기 or 재시도 대기)
    private String method;
    private LocalDateTime approvedAt;
    private List<RefundItem> refunds;

    public PaymentDetailResponse(OrderEntity order, PaymentEntity payment, List<PaymentCancelEntity> cancels){
        this.orderId = order.getId();
        this.orderStatus = order.getStatus().name();
        this.paymentStatus = payment.getStatus().name();
        this.amount = payment.getAmount();
        // [1] 환불 완료 금액: DONE인 환불만 더함 (요청 중·실패는 아직 돈이 안 돌아감)
        this.refundedAmount = cancels.stream()
                .filter(c -> c.getStatus() == PaymentCancelStatus.DONE)
                .mapToInt(PaymentCancelEntity::getCancelAmount)
                .sum();
        // [2] 처리 중: 환불할 금액이 남았는데 요청 중(REQUESTED)이거나 실패(FAILED, 재시도 대기)한 기록이 있음
        this.refundInProgress = this.refundedAmount < this.amount && cancels.stream()
                .anyMatch(c -> c.getStatus() != PaymentCancelStatus.DONE);
        this.method = payment.getMethod();
        this.approvedAt = payment.getApprovedAt();
        this.refunds = cancels.stream().map(RefundItem::new).toList();
    }

    @Getter 
    public static class RefundItem {
        private int amount;
        private String reason;
        private String status;            // REQUESTED, DONE, FAILED
        private LocalDateTime canceledAt; // 환불 완료 시각 (DONE일 때만)

        public RefundItem(PaymentCancelEntity cancel){
            this.amount = cancel.getCancelAmount();
            this.reason = cancel.getCancelReason();
            this.status = cancel.getStatus().name();
            this.canceledAt = cancel.getCanceledAt();
        }
    }
}
