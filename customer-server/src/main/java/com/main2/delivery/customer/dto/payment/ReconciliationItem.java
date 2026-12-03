package com.main2.delivery.customer.dto.payment;

import com.main2.delivery.core.entity.ReconciliationType;

import lombok.Getter;

// 이번 대사에서 찾은 불일치 1건
@Getter 
public class ReconciliationItem {
    private String type;
    private String description;
    private boolean autoFixable;
    private Long orderId;
    private Long paymentId;
    private String detail;  // 상태-금액 등 확인용 값
    
    public ReconciliationItem(ReconciliationType type, Long orderId, Long paymentId, String detail){
        this.type = type.name();
        this.description = type.getDescription();
        this.autoFixable = type.isAutoFixable();
        this.orderId = orderId;
        this.paymentId = paymentId;
        this.detail = detail;
    }
}
