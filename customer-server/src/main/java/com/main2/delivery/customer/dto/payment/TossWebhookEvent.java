package com.main2.delivery.customer.dto.payment;

import javax.xml.crypto.Data;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 토스 웹훅 본문 중 우리가 쓰는 값만 (나머지 필드는 무시: 라이브에서 필드가 빠져 와도 깨지지 않게)
// 본문 내용은 믿지 않고 orderId로 토스에 다시 조회함
@JsonIgnoreProperties (ignoreUnknown = true)
public record TossWebhookEvent(String eventType, String createdAt, Data data) {
    @JsonIgnoreProperties (ignoreUnknown = true)
    public record Data(String orderId, String status){
    }

    public String orderId(){
        return data == null ? null : data.orderId();
    }
}
