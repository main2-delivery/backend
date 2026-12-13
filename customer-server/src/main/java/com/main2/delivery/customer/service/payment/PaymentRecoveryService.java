package com.main2.delivery.customer.service.payment;

import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// "돈은 나갔는데 주문이 없는" 상태를 남기지 않기 
// 고객은 이미 실패 화면을 봤으니(다시 주문할 수 있음) 몰래 확정하지 않고 보상 취소(환불)
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class PaymentRecoveryService {
    private final PaymentRecoverer paymentRecoverer;
    private final PaymentRefundService paymentRefundService;
    private final TossPaymentsClient tossPaymentsClient;

    // [1] 보상 취소: 승인 기록 -> 주문 만료 -> 전액 환불
    public void compensate(Long paymentId, TossConfirmResult approved, String reason){
        try{
            Long orderId = paymentRecoverer.markApprovedForCompensation(paymentId, approved);
            if(orderId == null){
                return; // 다른 쪽(즉시 보상-스케쥴러)이 이미 처리
            }
            paymentRefundService.refundAll(orderId, reason);
            log.warn("보상 취소 paymentId={} orderId={}", paymentId, orderId);
        }catch(RuntimeException e){
            // DB가 아직 안되면 CONFIRMING으로 남음 -> 복귀 스케쥴러가 다시 시도
            log.error("보상 취소 실패 paymentId={} -> 복구 스케쥴러가 재시도", paymentId, e);
        }
    }

    // 검증9단계: [2] CONFIRMING으로 오래 멈춘 결제 복구(서버가 승인 중에 죽은 경우 등): 토스에 물어보고 결정
    public void recover(Long paymentId, String pgOrderId){
        TossConfirmResult result;
        try{
            result = tossPaymentsClient.getByOrderId(pgOrderId);
        }catch(TossPaymentException e){
            if(e.isPaymentNotFound()){
                paymentRecoverer.markNotApproved(paymentId, e.getCode(), e.getRaw());
                log.info("복구: 토스 승인 기록 없음 paymentId={} -> FAILED", paymentId);
            }else{
                log.warn("복구: 토스 조회 실패 paymentId={} code={} -> 다음에 재시도", paymentId, e.getCode());
            }
            return;
        }catch(ResourceAccessException e){
            log.warn("복구: 토스 응답 없음 paymentId={} -> 다음에 재시도", paymentId);
            return;
        }

        String status = result.payment().status();
        if("DONE".equals(status)){
            compensate(paymentId, result, "보상 취소: 승인 후 주문 확정 실패");
        }else if("CANCELED".equals(status) || "PARTIAL_CANCELED".equals(status)){
            log.warn("복구: 토스에서 이미 취소된 결제 paymentId={} -> 수동 확인 필요", paymentId);
        }else{
            paymentRecoverer.markNotApproved(paymentId, status, result.raw());
            log.info("복구: 토스 상태 {} (승인 안 됨) paymentId={} -> FAILED", status, paymentId);
        }
    }
}
