package com.main2.delivery.customer.service.payment;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

// 매일 새벽 4시(한국 시간) 결제 대사 (주문이 적은 시간)
@Component 
@RequiredArgsConstructor 
public class PaymentReconciliationScheduler {
    private final PaymentReconciliationService paymentReconciliationService;

    @Scheduled (cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void reconcileDaily(){
        paymentReconciliationService.reconcile();
    }
}
