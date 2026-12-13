package com.main2.delivery.customer.service.payment;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.service.coupon.CouponRestorer;

import lombok.RequiredArgsConstructor;

// 결제대기 만료 1건 (결제,주문을 한 트랜잭션에서)
@Component 
@RequiredArgsConstructor 
public class PaymentExpirer {
    static final List<PaymentStatus> WAITING = List.of(PaymentStatus.READY, PaymentStatus.FAILED);

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final CouponRestorer couponRestorer;

    // 결제를 먼저 조건부로 만료 -> 성공했을 때만 주문도 만료 그 사이 승인이 시작됐으면 아무것도 안함
    @Transactional 
    public boolean expire(Long paymentId, Long orderId){
        if(paymentRepository.expireIfWaiting(paymentId, WAITING, PaymentStatus.EXPIRED) == 0){
            return false;
        }
        orderRepository.expireIfPaymentPending(orderId, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_EXPIRED);
        couponRestorer.restore(orderId);
        return true;
    }
}
