package com.main2.delivery.customer.service.payment;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.service.coupon.CouponRestorer;

import lombok.RequiredArgsConstructor;

// 승인 중(CONFIRMING)으로 멈춘 결제 복구의 DB 부분
@Component 
@RequiredArgsConstructor 
public class PaymentRecoverer {
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final CouponRestorer couponRestorer;

    // [1] 토스는 승인됐는데 우리 확정이 안 된 결제: 승인 기록(DONE)만 남기고 주문은 확정하지 않음(만료)
    //     → 이어서 전액 환불. CONFIRMING일 때만 (겹쳐도 1번). 환불할 주문 번호, 이미 처리됐으면 null
    @Transactional 
    public Long markApprovedForCompensation(Long paymentId, TossConfirmResult result){
        PaymentEntity payment = paymentRepository.findById(paymentId).orElse(null);
        if(payment == null){
            return null;
        }
        Long orderId = payment.getOrder().getId();
        TossPaymentResponse toss = result.payment();
        int changed = paymentRepository.markApprovedIfConfirming(paymentId, toss.paymentKey(), toss.method(), toss.approvedAtKst(), result.raw(), PaymentStatus.CONFIRMING, PaymentStatus.DONE);
        if(changed == 0){
            return null;
        }
        // 업주에게 알리지 않은 주문이라 ORDER_CREATED 없이 끝냄
        orderRepository.expireIfPaymentPending(orderId, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_EXPIRED);
        couponRestorer.restore(orderId);
        return orderId;
    }

    // [2] 토스에 승인 기록이 없음 -> 돈 안 나감. FAILED (주문은 결제대기 -> 만료 스케쥴러가 정리)
    @Transactional 
    public void markNotApproved(Long paymentId, String code, String raw){
        paymentRepository.markFailedIfConfirming(paymentId, code, "토스에 승인 기록 없음(복구)", raw,PaymentStatus.CONFIRMING, PaymentStatus.FAILED);
    }
}
