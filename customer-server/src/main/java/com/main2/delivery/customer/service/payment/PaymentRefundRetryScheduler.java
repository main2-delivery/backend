package com.main2.delivery.customer.service.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentCancelStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.customer.repository.payment.PaymentCancelRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 환불 재시도 (DUDU-103)
// [1] 응답 없이 멈춘 환불(REQUESTED) → 같은 멱등키로 다시 요청
// [2] 환불해야 하는데 안 된 결제(토스 거절·준비 단계에서 멈춤) → 새로 환불. 실패가 N번(기본 3) 쌓이면 멈추고 사람이 확인
@Slf4j 
@Component 
@RequiredArgsConstructor 
public class PaymentRefundRetryScheduler {
    private static final List<OrderStatus> REFUND_ORDER_STATUSES =  List.of(OrderStatus.CANCELED, OrderStatus.REJECTED, OrderStatus.PAYMENT_EXPIRED);

    private final PaymentCancelRepository paymentCancelRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentRefundService paymentRefundService;

    @Value("${payment.refund-retry-minutes:2}")
    private int retryMinutes;

    @Value ("${payment.refund-max-attempts:3}")
    private long maxAttempts;

    @Scheduled(fixedDelay = 60_000, initialDelay = 50_000)
    public void retryRefunds(){
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(retryMinutes);

        // [1] 응답 없이 멈춘 환불 
        List<PaymentCancelEntity> stuck = paymentCancelRepository.findStuck(PaymentCancelStatus.REQUESTED, cutoff, PageRequest.of(0, 50));
        for(PaymentCancelEntity cancel : stuck){
            try{
                paymentRefundService.retryRequested(cancel.getId());
            }catch(RuntimeException e){
                log.error("멈춘 환불 재요청 실패 cancelId={}", cancel.getId(), e);
            }
        }

        // [2] 환불해야 하는데 안된 결제
        List<PaymentEntity> needed = paymentRepository.findRefundNeeded(PaymentStatus.DONE, REFUND_ORDER_STATUSES, PaymentCancelStatus.REQUESTED, PaymentCancelStatus.FAILED, maxAttempts, cutoff, PageRequest.of(0,50  ));
        for(PaymentEntity payment : needed){
            Long orderId = payment.getOrder().getId();
            log.warn("환불 재시도 paymentId={} orderId={} 주문상태={}", payment.getId(), orderId, payment.getOrder().getStatus());
            paymentRefundService.refundAll(orderId, "환불 재시도: 주문" + payment.getOrder().getStatus());
        }
    }
}