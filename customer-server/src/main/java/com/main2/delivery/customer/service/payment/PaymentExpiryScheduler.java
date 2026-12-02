package com.main2.delivery.customer.service.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 결제창에서 이탈한 주문 정리: 결제대기로 N분(기본 15분) 넘은 주문 → PAYMENT_EXPIRED (DUDU-103)
// 장바구니는 건드리지 않음 (다시 주문할 수 있게)
@Slf4j 
@Component 
@RequiredArgsConstructor 
public class PaymentExpiryScheduler {
    private static final int BATCH_SIZE = 100;  // 한번에 너무 많이 잡지 않게

    private final PaymentRepository paymentRepository;
    private final PaymentExpirer paymentExpirer;

    @Value("${payment.expire-minutes:15}")
    private int expireMinutes;

    // [1] 1분마다 (이전 실행이 끝나고 1분 뒤)
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void expireWaitingPayments(){
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(expireMinutes);
        List<PaymentEntity> targets = paymentRepository.findExpirable(PaymentExpirer.WAITING, cutoff, PageRequest.of(0, BATCH_SIZE));
        int expired = 0;
        for(PaymentEntity payment : targets){
            try{
                if(paymentExpirer.expire(payment.getId(), payment.getOrder().getId())){
                    expired++;
                }
            }catch(RuntimeException e){
                log.warn("결제대기 만료 실패 paymentId={} : {}", payment.getId(), e.getMessage());
            }
        }
        if(expired > 0){
            log.info("결제대기 만료 {}건 (기준 {}분)", expired, expireMinutes);
        }
    }
}
