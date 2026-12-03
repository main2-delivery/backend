package com.main2.delivery.customer.service.payment;

import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 환불: 준비(트랜잭션) → 토스 취소(트랜잭션 밖) → 결과 기록(트랜잭션)
// 주문 취소·거절은 이미 커밋된 뒤라 환불이 실패해도 예외를 던지지 않음 (실패는 payment_cancel에 기록 → 재시도 스케줄러)
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class PaymentRefundService {
    private final PaymentRefunder paymentRefunder;
    private final TossPaymentsClient tossPaymentsClient;

    // [1] 주문 전액 환불 (접수 전 고객 취소 - 업주 거절 - 보상 취소 - 재시도)
    public void refundAll(Long orderId, String reason){
        String cancelReason = reason.length() > 200 ? reason.substring(0, 200) : reason;    // 토스 취소 사유 200자 제한
        RefundTarget target;
        try{
            target = paymentRefunder.startFull(orderId, cancelReason);
        }catch(RuntimeException e){
            log.error("환불 준비 실패 orderId={} (재시도 스케줄러가 다시 환불)", orderId, e);
            return;
        }
        if(target == null){
            log.info("환불할 결제 없음 orderId={} (결제 전 주문-이미 환불)", orderId );
            return;
        }
        requestCancel(target);
    }

    // [2] 응답 없이 멈춘 환불(REQUESTED) 다시 요청
    // 같은 멱등키라 토스가 이미 환불했으면 그때 결과를, 아니면 지금 환불 → 두 번 환불되지 않음
    public void retryRequested(Long cancelId){
        RefundTarget target = paymentRefunder.loadRequested(cancelId);
        if(target == null){
            return;
        }
        log.warn("멈춘 환불 다시 요청 cancelId={} paymentId={}", cancelId, target.paymentId());
        requestCancel(target);
    }

    // [3] 토스 취소 호출 + 결과 기록 (토스 호출은 트랜잭션 밖)
    private void requestCancel(RefundTarget target){
        try{
            TossConfirmResult result = tossPaymentsClient.cancel(target.paymentKey(), target.reason(), target.amount(), target.idempotencyKey());
            paymentRefunder.done(target, result);
            log.info("환불 완료 paymentId={} amount={}", target.paymentId(), target.amount());
        }catch(TossPaymentException e){
            log.error("토스 환불 거절 paymentId={} code={} message={}", target.paymentId(), e.getCode(), e.getMessage());
            paymentRefunder.fail(target, e.getRaw());
        }catch(ResourceAccessException e){
            // 결과를 모름: REQUESTED로 남겨 둠 → 재시도 스케줄러가 같은 멱등키로 다시 물어봄
            log.error("토스 환불 응답 없음 paymentId={} cancelId={}", target.paymentId(), target.cancelId(), e);
        }catch(RuntimeException e){
            // 토스는 환불했는데 DB 기록이 실패한 경우도 REQUESTED로 남음 → 재시도 때 같은 결과를 받아 기록
            log.error("환불 결과 기록 실패 paymentId={} cancelId={}", target.paymentId(), target.cancelId(), e);
        }
    } 
}