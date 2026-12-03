package com.main2.delivery.customer.service.payment;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.core.entity.ReconciliationType;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;
import com.main2.delivery.customer.dto.payment.TossCheckTarget;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 토스 대사: 우리 DB의 결제 상태·잔액을 토스 기록과 비교 (읽기만, 고치지 않음)
// 토스 호출은 트랜잭션 밖에서 1건씩. 토스 장애(5xx·타임아웃)는 불일치가 아니라 "확인 못 함"
@Slf4j 
@Component 
@RequiredArgsConstructor 
public class TossReconciler {
    private final TossPaymentsClient tossPaymentsClient;

    public TossCheckResult check(List<TossCheckTarget> targets){
        List<ReconciliationItem> items = new ArrayList<>();
        Set<Long> unchecked = new HashSet<>();
        int checked = 0;

        for(TossCheckTarget target : targets){
            try{
                TossPaymentResponse toss = tossPaymentsClient.getByOrderId(target.pgOrderId()).payment();
                checked++;
                String mismatch = compare(target, toss);
                if(mismatch != null){
                    items.add(item(target, mismatch));
                }
            }catch(TossPaymentException e){
                if(e.getHttpStatus() == 404){
                    // [1] 토스에 결제 기록 없음: 우리도 돈을 안 받은 상태면 정상
                    checked++;
                    if(target.paid()){
                        items.add(item(target, "우리=" + target.status() + ".잔액 " + target.balanceAmount() + " , 토스=결제 기록 없음 "));
                    }
                }else{
                    log.warn("토스 대사: 조회 실패 paymentId={} status={} code={}", target.paymentId(), e.getHttpStatus(), e.getCode());
                    unchecked.add(target.paymentId());
                }
            }catch(ResourceAccessException e){
                log.warn("토스 대사: 토스 응답 없음 paymentId={}", target.paymentId());
                unchecked.add(target.paymentId());
            }
        }
        return new TossCheckResult(items, checked, unchecked);
    }

    // [2] 비교: 다르면 설명 같은면 null
    private String compare(TossCheckTarget target, TossPaymentResponse toss){
        String tossStatus = toss.status();
        int tossBalance = toss.balanceAmount() == null ? 0 : toss.balanceAmount();
        if(!target.paid()){
            // 우리는 승인 전-실패-만료인데 토스는 돈을 받아 둔 상태 (가장위험함)
            boolean tossHoldsMoney = "DONE".equals(tossStatus) || "PARTIAL_CANCELED".equals(tossStatus);
            return tossHoldsMoney
                    ? "우리=" + target.status() + ", 토스=" + tossStatus + ".잔액 " + tossBalance + " (돈은 나갔는데 우리는 미결제로 앎)"
                    : null;
        }
        if(!target.status().equals(tossStatus) || target.balanceAmount() != tossBalance){
            return "우리=" + target.status() + ".잔액 " + target.balanceAmount() + ", 토스=" + tossStatus + ".잔액 " + tossBalance;
        }
        return null;
    }

    private ReconciliationItem item(TossCheckTarget target, String detail){
        return new ReconciliationItem(ReconciliationType.TOSS_MISMATCH, target.orderId(), target.paymentId(), detail);
    }
}
