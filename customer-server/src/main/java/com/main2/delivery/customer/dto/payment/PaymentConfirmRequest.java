package com.main2.delivery.customer.dto.payment;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 토스 결제창 successUrl로 받은 값을 앱이 그대로 보냄 (금액은 믿지 않고 서버 값과 비교만)
@Getter 
@Setter 
@NoArgsConstructor 
public class PaymentConfirmRequest {
    private String paymentKey;
    private String orderId;     // 토스 orderId = 우리 pg_order_id
    private Integer amount;
}
