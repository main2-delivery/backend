package com.main2.delivery.customer.dto.order;

import java.util.List;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.PaymentEntity;

import lombok.Getter;

@Getter
public class OrderCreateResponse {
    private Long orderId;
    private String status;      // PAYMENT_PENDING (결제대기) / 이미 결제된 주문이면 PENDING 등
    private int menuAmount;
    private int deliveryFee;
    private int totalAmount;
    private int discountAmount;

    // 토스 결제창에 넘길 값 (결제가 생기기 전 예전 주문은 null)
    private String pgOrderId;   // 토스 orderId
    private String orderName;   // "후라이드 외 2건" (토스 결제창 표시, 100자 이하)
    private Integer amount;     // 결제 금액 (서버가 고정한 값)

    public OrderCreateResponse(OrderEntity order, PaymentEntity payment, List<OrderItemEntity> items){
        this.orderId = order.getId();
        this.status = order.getStatus().name();
        this.menuAmount = order.getMenuAmount();
        this.deliveryFee = order.getDeliveryFee();
        this.discountAmount = order.getDiscountAmount();
        this.totalAmount = order.getTotalPrice();
        if(payment != null){
            this.pgOrderId = payment.getPgOrderId();
            this.amount = payment.getAmount();
        }
        this.orderName = orderName(items);
    }

    // [1] 토스 결제창 상품명
    private String orderName(List<OrderItemEntity> items){
        if(items.isEmpty()){
            return "띱 주문";
        }
        String first = items.get(0).getMenuName();
        String name = items.size() == 1 ? first : first + " 외 " + (items.size() - 1) + "건";
        return name.length() > 100 ? name.substring(0, 100) : name;
    }
}