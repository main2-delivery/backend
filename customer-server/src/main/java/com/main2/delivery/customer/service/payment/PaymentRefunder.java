package com.main2.delivery.customer.service.payment;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentCancelStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.repository.payment.PaymentCancelRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 환불의 DB 부분(짧은 트랜잭션들). 토스 호출은 PaymentRefundService가 이 사이에서 함
@Component 
@RequiredArgsConstructor 
public class PaymentRefunder {
    private final PaymentRepository paymentRepository;
    private final PaymentCancelRepository paymentCancelRepository;

    // [1] 전액 환불 준비: 잔액 조건부 차감 + 환불 기록(REQUESTED). 환불할 게 없으면 null
    @Transactional 
    public RefundTarget startFull(Long orderId, String reason){
        PaymentEntity payment = paymentRepository.findByOrderId(orderId).orElse(null);
        // 결제가 없거나(예전 주문) 승인 안 된 결제(결제대기-실패) 이미 전액 환불된 결제는 환불할게 없음
        if(payment == null || payment.getStatus() != PaymentStatus.DONE){
            return null;
        }
        Long paymentId = payment.getId();
        String paymentKey = payment.getPaymentKey();
        int amount = payment.getBalanceAmount();

        // 이중 환불 방지: 잔액을 줄이는 데 성공한 요청만 환불(동시에 와도 1건)
        if(paymentRepository.deductBalance(paymentId, amount) == 0){
            return null;
        }
        PaymentCancelEntity cancel = paymentCancelRepository.save(PaymentCancelEntity.builder()
                    .payment(paymentRepository.getReferenceById(paymentId))
                    .cancelAmount(amount)
                    .cancelReason(reason)
                    .idempotencyKey(UUID.randomUUID().toString())
                    .build());   
        return new RefundTarget(cancel.getId(), paymentId, paymentKey, amount, cancel.getIdempotencyKey(), reason);
    }

    // [2] 응답 없이 멈춘 환불을 다시 보낼 값 (아직 REQUESTED일 때만, 아니면 null)
    @Transactional(readOnly = true)
    public RefundTarget loadRequested(Long cancelId){
        PaymentCancelEntity cancel = paymentCancelRepository.findById(cancelId).orElse(null);
        if(cancel == null || cancel.getStatus() != PaymentCancelStatus.REQUESTED){
            return null;
        }
        PaymentEntity payment = cancel.getPayment();
        return new RefundTarget(cancel.getId(), payment.getId(), payment.getPaymentKey(),
                cancel.getCancelAmount(), cancel.getIdempotencyKey(), cancel.getCancelReason());
    }

    // [3] 환불 성공: 환불 DONE + 결제상태(잔액 0이면 CANCELED). 이미 기록된 환불이면 아무것도 안 함
    @Transactional 
    public void done(RefundTarget target, TossConfirmResult result){
        TossPaymentResponse.TossCancel last = result.payment().lastCancel();
        int changed = paymentCancelRepository.markDoneIfRequested(target.cancelId(),
                PaymentCancelStatus.REQUESTED, PaymentCancelStatus.DONE,
                last == null ? null : last.transactionKey(),
                last == null ? null : last.canceledAtKst(),
                result.raw());
        if(changed == 0){
            return;
        }
        paymentRepository.findById(target.paymentId()).ifPresent(PaymentEntity::updateCancelStatus);
    }

    // [4] 환불 실패: 환불 FAILED + 잔액 되돌림. 이미 처리된 환불이면 잔액을 또 되돌리지 않음
    @Transactional 
    public void fail(RefundTarget target, String raw){
        int changed = paymentCancelRepository.markFailedIfRequested(target.cancelId(),
                PaymentCancelStatus.REQUESTED, PaymentCancelStatus.FAILED, raw);
        if(changed == 0){
            return;
        }
        paymentRepository.restoreBalance(target.paymentId(), target.amount());
    }
}