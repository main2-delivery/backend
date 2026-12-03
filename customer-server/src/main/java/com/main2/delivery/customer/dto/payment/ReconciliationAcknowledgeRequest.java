package com.main2.delivery.customer.dto.payment;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter 
@Setter 
@NoArgsConstructor 
public class ReconciliationAcknowledgeRequest {
    private String note;    // 확인 메모 (필수, 255자 이하)
}