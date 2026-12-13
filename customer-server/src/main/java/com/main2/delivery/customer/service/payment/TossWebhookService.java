package com.main2.delivery.customer.service.payment;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.PaymentCancelStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.core.entity.ReconciliationType;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;
import com.main2.delivery.customer.dto.payment.TossCheckTarget;
import com.main2.delivery.customer.dto.payment.TossWebhookEvent;
import com.main2.delivery.customer.repository.payment.PaymentCancelRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 토스 웹훅 처리 (DUDU-103): 본문은 믿지 않고 토스에 다시 조회해서 판단
// 토스 조회 실패·DB 오류는 예외로 던짐 → 컨트롤러가 500 → 토스가 재전송 (처리는 멱등)
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class TossWebhookService {
    private static final String PAYMENT_STATUS_CHANGED = "PAYMENT_STATUS_CHANGED";

    private final PaymentRepository paymentRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final TossPaymentsClient tossPaymentsClient;
    private final TossReconciler tossReconciler;
    private final ExternalCancelSyncer externalCancelSyncer;
    private final PaymentReconciliationRecorder paymentReconciliationRecorder;

    public WebhookResult handle(TossWebhookEvent event){
        // [1] 관심 있는 이벤트인지
        if(event == null || !PAYMENT_STATUS_CHANGED.equals(event.eventType()) || event.orderId() == null){
            return WebhookResult.IGNORED;
        }
        String orderId = event.orderId();

        // [2] 우리 결제인지 
        PaymentEntity payment = paymentRepository.findByPgOrderId(orderId).orElse(null);
        if(payment == null){
            log.info("토스 웹훅: 우리에게 없는 결제 orderId={}", orderId);
            return WebhookResult.IGNORED;
        }
        Long paymentId = payment.getId();
        // [3] 진행 중이면 스케쥴러에 맡김 (우리 환불의 웹훅이 기록보다 먼저 와도 오판하지 않게)
        if(payment.getStatus() == PaymentStatus.CONFIRMING
                || paymentCancelRepository.existsByPaymentIdAndStatus(paymentId, PaymentCancelStatus.REQUESTED)){
            return WebhookResult.IN_PROGRESS;
        }

        // 검증10단계: 토스에 기록 검증 [4] 본문 대신 토스에 다시 조회
        TossConfirmResult truth;
        try{
            truth = tossPaymentsClient.getByOrderId(orderId);
        }catch(TossPaymentException e){
            if(e.isPaymentNotFound()){
                log.warn("토스 웹훅: 토스에 결제 기록 없음(위조 의심) orderId={}", orderId);
                return WebhookResult.IGNORED;
            }
            throw e;    // 토스 장애 -> 500 -> 재전송
        }
        TossPaymentResponse toss = truth.payment();
        TossCheckTarget target = new TossCheckTarget(paymentId, payment.getOrder().getId(), orderId,
                payment.getStatus().name(), payment.getBalanceAmount());

        // [5] 토스에서 직접 취소됨 (우리는 승인 상태인데 토스 잔액이 더 적음) -> 우리 DB에 반영
        int tossBalance = toss.balanceAmount() == null ? 0 : toss.balanceAmount();
        boolean tossCanceled = "CANCELED".equals(toss.status()) || "PARTIAL_CANCELED".equals(toss.status());
        if(target.paid() && tossCanceled && tossBalance < payment.getBalanceAmount()){
            boolean synced = externalCancelSyncer.sync(paymentId, payment.getBalanceAmount(), toss, truth.raw());
            log.warn("토스 웹훅: 토스에서 직접 취소된 결제 반영 paymentId={} 잔액 {} -> {} ({})", paymentId, payment.getBalanceAmount(), tossBalance, synced ? "반영" : "그사이 바뀌어 건너뜀");
            return synced ? WebhookResult.SYNCED : WebhookResult.IN_PROGRESS;
        }

        // [6] 그 밖의 차이는 자동으로 고치지 않고 대사 기록 -> 사람이 확인
        String mismatch = tossReconciler.compare(target, toss);
        if(mismatch != null){
            paymentReconciliationRecorder.recordOne(new ReconciliationItem(ReconciliationType.TOSS_MISMATCH, target.orderId(), paymentId, mismatch), LocalDateTime.now());
            log.error("토스 웹훅: 불일치 기록 paymentId={} {}", paymentId, mismatch);
            return WebhookResult.MISMATCH_RECORDED;
        }
        return WebhookResult.MATCHED;
                
    }
}
