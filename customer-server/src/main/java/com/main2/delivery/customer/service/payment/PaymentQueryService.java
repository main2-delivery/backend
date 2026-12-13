package com.main2.delivery.customer.service.payment;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.customer.dto.payment.PaymentDetailResponse;
import com.main2.delivery.customer.exception.OrderErrorCode;
import com.main2.delivery.customer.exception.PaymentErrorCode;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentCancelRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 결제 조회 전용 (승인-환불 로직과 분리)
@Service 
@RequiredArgsConstructor 
public class PaymentQueryService {
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentCancelRepository paymentCancelRepository;

    // [1] 주문의 결제/환불 내역 (남의주문이면 404, 결제없는 엣날 주문도 404)
    @Transactional (readOnly = true)
    public PaymentDetailResponse getPayment(Long userId, Long orderId){
        OrderEntity order = orderRepository.findByIdAndUserId(orderId, userId).orElseThrow(()->new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        PaymentEntity payment = paymentRepository.findByOrderId(orderId).orElseThrow(()->new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));
        List<PaymentCancelEntity> cancels = paymentCancelRepository.findByPaymentIdOrderByIdAsc(payment.getId());
        return new PaymentDetailResponse(order, payment, cancels);
    }
}
