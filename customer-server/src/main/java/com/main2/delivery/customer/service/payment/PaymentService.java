package com.main2.delivery.customer.service.payment;

import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.PaymentConfirmRequest;
import com.main2.delivery.customer.dto.payment.PaymentConfirmResponse;
import com.main2.delivery.customer.exception.PaymentErrorCode;
import com.main2.delivery.customer.service.timedeal.TimeDealService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 결제 승인: 검증(트랜잭션 ①) → [타임딜 선착순 차감] → 토스 승인(트랜잭션 밖) → 응답 검증 → 기록(트랜잭션 ②)
// 토스 호출을 트랜잭션 안에 두면 토스가 느릴 때 DB 연결을 계속 붙잡아서 일부러 나눔
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class PaymentService {
    private final PaymentConfirmer paymentConfirmer;
    private final TossPaymentsClient tossPaymentsClient;
    private final PaymentRecoveryService paymentRecoveryService;
    // DUDU-113 타임딜: 토스 승인 직전 선착순 차감, 승인 실패 시 되돌림
    private final TimeDealService timeDealService;

    // [1] 결제 승인
    public PaymentConfirmResponse confirm(Long userId, PaymentConfirmRequest req){
        checkRequest(req);
        PaymentConfirmTarget target = paymentConfirmer.start(userId, req);

        // DUDU-113 타임딜: 토스 승인 직전에 선착순 차감 (Redis Lua)
        // 돈이 빠지기 전에 판정해야 마감된 사람에게 환불할 일이 없음 → 실패하면 승인 안 하고 끝
        if(target.timeDealId() != null){
            try{
                timeDealService.claim(target.timeDealId(), userId, target.orderId());
            }catch(BusinessException e){
                paymentConfirmer.fail(target.paymentId(), e.getErrorCode().name(), e.getMessage(), null);
                throw e;
            }
        }

        // 검증6단계 : 멱등키를 붙여 토스 승인(트랜젝션 밖)
        TossConfirmResult result;
        try{
            result = tossPaymentsClient.confirm(req.getPaymentKey(), target.pgOrderId(), target.amount(), target.idempotencyKey());
        }catch(TossPaymentException e){
            if(e.isConfirmedFailure()){
                // 카드 거절-한도 초과 등: 실패 확정
                paymentConfirmer.fail(target.paymentId(), e.getCode(), e.getMessage(), e.getRaw());
                rollbackTimeDeal(target, userId);   // DUDU-113 타임딜: 결제 실패 확정 → 잡아 둔 수량 되돌림
                throw new BusinessException(PaymentErrorCode.PAYMENT_CONFIRM_FAILED, e.getMessage());
            }
            paymentConfirmer.release(target.paymentId());
            if(e.isOurConfigError()){
                log.error("토스 인증 실패 -> TOSS_SECRET_KEY 확인 필요 code={}", e.getCode());
                rollbackTimeDeal(target, userId);   // DUDU-113 타임딜: 승인 안 됨 확정 → 되돌림
                throw new BusinessException(PaymentErrorCode.PAYMENT_PG_ERROR);
            }
            // DUDU-113 타임딜: 토스 5xx는 결과를 모름 → 수량 유지 (같은 주문 재시도면 Lua가 통과시킴)
            throw new BusinessException(PaymentErrorCode.PAYMENT_PG_UNAVAILABLE);   // 토스 5xx
        }catch(ResourceAccessException e){
            // 타임아웃-연결 실패: 결과를 모름 -> READY로 되돌림
            // 다시 시도하면 같은 멱등키라 토스가 처음 결과를 돌려줌 (결제 조회로 확인은 DUDU-103)
            // DUDU-113 타임딜: 결과를 모르니 수량은 되돌리지 않음
            log.warn("토스 승인 응답 없음 paymentId={} : {}", target.paymentId(), e.getMessage());
            paymentConfirmer.release(target.paymentId());
            throw new BusinessException(PaymentErrorCode.PAYMENT_PG_UNAVAILABLE);
        }

        // 검증7단계 : 토스 응답이 우리가 요청한것과 같은지 (응답도 그대로 믿지 않음)
        String mismatch = verifyResponse(target, req, result.payment());
        if(mismatch != null){
            // 돈은 나갔는데 내용이 다름 -> 주문 확정 안함. 자동보상 취소는 dudu-103
            log.error("토스 승인 응답 불일치 paymentId={} {} -> 보상 취소 필요", target.paymentId(), mismatch);
            paymentConfirmer.fail(target.paymentId(), "RESPONSE_MISMATCH", mismatch, result.raw());
            rollbackTimeDeal(target, userId);   // DUDU-113 타임딜: 주문 확정 안 함 → 되돌림
            throw new BusinessException(PaymentErrorCode.PAYMENT_PG_ERROR);
        }

        // 8단계: 토스는 돈 받았지만 우리 저장이 실패하면 환불
        try{
            return paymentConfirmer.complete(target.paymentId(), result);
        }catch(RuntimeException e){
            // 승인은 됐는데 우리 DB 확정 실패 → 바로 보상 취소 (실패하면 복구 스케줄러가 재시도)
            log.error("토스 승인 후 주문 확정 실패 paymentId={} → 보상 취소", target.paymentId(), e);
            paymentRecoveryService.compensate(target.paymentId(), result, "보상 취소: 승인 후 주문 확정 실패");
            rollbackTimeDeal(target, userId);   // DUDU-113 타임딜: 보상 취소 → 되돌림
            throw new BusinessException(PaymentErrorCode.PAYMENT_PG_ERROR, "주문을 확정하지 못해 결제를 자동으로 취소했어요. 다시 주문해 주세요.");
        }
    }

    // DUDU-113 타임딜: 차감 되돌림 (이 주문으로 잡은 것만, 실패해도 결제 흐름은 막지 않음)
    private void rollbackTimeDeal(PaymentConfirmTarget target, Long userId){
        if(target.timeDealId() == null){
            return;
        }
        try{
            timeDealService.rollback(target.timeDealId(), userId, target.orderId());
        }catch(RuntimeException e){
            log.warn("타임딜 되돌림 실패 dealId={} orderId={} : {}", target.timeDealId(), target.orderId(), e.getMessage());
        }
    }

    // 응답 검증: 문제 있으면 이유, 없으면 null
    private String verifyResponse(PaymentConfirmTarget target, PaymentConfirmRequest req, TossPaymentResponse toss){
        if(!"DONE".equals(toss.status())){
            return "status=" + toss.status();
        }
        if(!target.pgOrderId().equals(toss.orderId())){
            return "orderId=" + toss.orderId();
        }
        if(toss.totalAmount() == null || toss.totalAmount() != target.amount()){
            return "totalAmount=" + toss.totalAmount();
        }
        if(!req.getPaymentKey().equals(toss.paymentKey())){
            return "paymentKey 다름";
        }
        return null;
    }


    private void checkRequest(PaymentConfirmRequest req){
        if(req == null || isBlank(req.getPaymentKey()) || isBlank(req.getOrderId()) || req.getAmount() == null || req.getAmount() <= 0){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "paymentKey, orderId, amount는 필수");
        }
        if(req.getPaymentKey().length() > 200 || req.getOrderId().length() > 64){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "paymentKey 200자, orderId 64자 이하");
        }
    }

    private boolean isBlank(String s){
        return s == null || s.isBlank();
    }
}