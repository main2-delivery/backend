package com.main2.delivery.customer.service.payment;

import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 환불: 준비(트랜잭션) → 토스 취소(트랜잭션 밖) → 결과 기록(트랜잭션)
// 주문 취소·거절은 이미 커밋된 뒤라 환불이 실패해도 예외를 던지지 않음 (실패는 payment_cancel에 기록)
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class PaymentRefundService {
    private final PaymentRefunder paymentRefunder;
    private final TossPaymentsClient tossPaymentsClient;

    // [1] 주문 전액 환불 (접수 전 고객 취소 - 업주 거절)
    public void refundAll(Long orderId, String reason){
        String cancelReason = reason.length() > 200 ? reason.substring(0, 200) : reason;    // 토스 취소 사유 200자 제한
        RefundTarget target;
        try{
            target = paymentRefunder.startFull(orderId, cancelReason);
        }catch(RuntimeException e){
            log.error("환불 준비 실패 orderId={}", orderId, e);
            return;
        }
        if(target == null){
            log.info("환불할 결제 없음 orderId={} (결제 전 주문-이미 환불)", orderId );
            return;
        }

        try{
            TossConfirmResult result = tossPaymentsClient.cancel(target.paymentKey(), cancelReason, target.amount(), target.idempotencyKey());
            paymentRefunder.done(target, result);
            log.info("환불 완료 orderId={} amount={}", orderId, target.amount());
        }catch(TossPaymentException e){
            log.error("토스 환불 거절 orderId={} code={} message={}", orderId, e.getCode(), e.getMessage());
            paymentRefunder.fail(target, e.getRaw());
        }catch(ResourceAccessException e){
            // 결과를 모름: REQUESTED로 남겨 둠 (같은 멱등키로 다시 물어보면 안전, 조회 재시도는 DUDU-103)
            log.error("토스 환불 응답 없음 orderId={} cancelId={}", orderId, target.cancelId(), e);
        }
    } 
}
