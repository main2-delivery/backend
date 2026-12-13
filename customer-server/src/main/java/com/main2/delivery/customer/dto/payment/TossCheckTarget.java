package com.main2.delivery.customer.dto.payment;

// 토스와 비교할 결제 1건 (우리 DB 값)
public record TossCheckTarget(Long paymentId, Long orderId, String pgOrderId, String status, int balanceAmount) {
    // 돈이 나간 적 있는 상태인지
    public boolean paid(){
        return "DONE".equals(status) || "PARTIAL_CANCELED".equals(status) || "CANCELED".equals(status);
    }    
}
