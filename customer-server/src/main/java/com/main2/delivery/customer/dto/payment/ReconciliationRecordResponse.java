package com.main2.delivery.customer.dto.payment;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.PaymentReconciliationEntity;

import lombok.Getter;

// 저장된 불일치 기록 1건 (미해결 목록·확인 처리 응답)
@Getter 
public class ReconciliationRecordResponse {
    private Long id;
    private String type;
    private String description;
    private boolean autoFixable;
    private Long paymentId;
    private Long orderId;
    private String detail;
    private String status;
    private String note;
    private LocalDateTime detectedAt;
    private LocalDateTime lastSeenAt;

    public ReconciliationRecordResponse(PaymentReconciliationEntity entity){
        this.id = entity.getId();
        this.type = entity.getType().name();
        this.description = entity.getType().getDescription();
        this.autoFixable = entity.getType().isAutoFixable();
        this.paymentId = entity.getPaymentId();
        this.orderId = entity.getOrderId();
        this.detail = entity.getDetail();
        this.status = entity.getStatus().name();
        this.note = entity.getNote();
        this.detectedAt = entity.getDetectedAt();
        this.lastSeenAt = entity.getLastSeenAt();
    }
}