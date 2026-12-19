package com.main2.delivery.customer.dto.order;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter 
@Setter 
@NoArgsConstructor 
public class OrderCreateRequest {
    private String orderKey;    // 앱이 주문서 진입 시 만든 값 (재시도 때 같은 값)
    private Long addressId;     // 배달 주소
    private String requestNote; // 요청사항
    private String paymentMethod;   // CARD / EASY_PAY  
    private Integer expectedDeliveryFee;   // 주문서에서 본 배달팁 (다르면 409, 없으면 비교 안 함. DUDU-62)
    private Long couponId;                 // 쓸 쿠폰 (없으면 null, DUDU-41)
    // DUDU-113 타임딜: 앱이 타임딜 화면으로 들어온 경우에만 보냄 (없으면 정가)
    private Long timeDealId;
}