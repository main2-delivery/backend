package com.main2.delivery.customer.dto.payment;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.PaymentEntity;

import lombok.Getter;

@Getter 
public class PaymentConfirmResponse {
    private Long orderId;           // 우리 주문 번호 (앱은 이걸로 추적 화면)
    private String orderStatus;     // PENDING (접수 대기)
    private String paymentStatus;   // DONE
    private int amount;
    private String method;
    private LocalDateTime approvedAt;

    public PaymentConfirmResponse(OrderEntity order, PaymentEntity payment){
        this.orderId = order.getId();
        this.orderStatus = order.getStatus().name();
        this.paymentStatus = payment.getStatus().name();
        this.amount = payment.getAmount();
        this.method = payment.getMethod();
        this.approvedAt = payment.getApprovedAt();
    }
}
