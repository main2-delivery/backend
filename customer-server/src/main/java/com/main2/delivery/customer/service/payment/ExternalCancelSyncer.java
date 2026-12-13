package com.main2.delivery.customer.service.payment;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.repository.payment.PaymentCancelRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 토스에서 직접 취소된 결제(콘솔 환불 등)를 우리 DB에 반영 (한 트랜잭션)
@Component 
@RequiredArgsConstructor 
public class ExternalCancelSyncer {
    private static final String EXTERNAL_REASON = "토스에서 직접 취소(웹훅으로 반영)";

    private final PaymentRepository paymentRepository;
    private final PaymentCancelRepository paymentCancelRepository;

    // 반영했으면 true, 그 사이 잔액이 바껴서 건너뛰었으면 false
    @Transactional 
    public boolean sync(Long paymentId, int ourBalance, TossPaymentResponse toss, String raw){
        int tossBalance = toss.balanceAmount() == null ? 0 : toss.balanceAmount();
        // [1] 우리 잔액이 그대로일 때만 토스 잔액으로 (조건부 UPDATE = 잠금)
        if(paymentRepository.syncBalanceIfUnchanged(paymentId, ourBalance, tossBalance) == 0){
            return false;
        }
        // [2] 토스 취소 내역 중 우리에게 없는 거래만 환불 기록 (DONE)으로 추가
        List<TossPaymentResponse.TossCancel> cancels = toss.cancels() == null ? List.of() : toss.cancels();
        for(TossPaymentResponse.TossCancel c : cancels){
            if(c.transactionKey() == null || paymentCancelRepository.existsByTransactionKey(c.transactionKey())){
                continue;
            }
            PaymentCancelEntity cancel = paymentCancelRepository.save(PaymentCancelEntity.builder()
                                .payment(paymentRepository.getReferenceById(paymentId))
                                .cancelAmount(c.cancelAmount() == null ? 0 : c.cancelAmount())
                                .cancelReason(EXTERNAL_REASON)
                                .idempotencyKey("ext-" + c.transactionKey())    // 우리가 보낸 요청이 아니라 토스 거래 키로
                                .build());
            cancel.done(c.transactionKey(), c.canceledAtKst(), raw);               
        }
        // [3] 결제 상태 맞추기 (잔액이 0이면 CANCELED, 남으면 PARTIAL_CANCELED)
        paymentRepository.findById(paymentId).ifPresent(PaymentEntity::updateCancelStatus);
        return true;
    }
}
