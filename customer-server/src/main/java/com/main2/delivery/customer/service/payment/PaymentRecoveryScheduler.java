package com.main2.delivery.customer.service.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 승인 중(CONFIRMING)으로 N분(기본 2분) 넘게 멈춘 결제 복구 (DUDU-103)
// 정상 승인은 토스 read 타임아웃(30초) 안에 끝나므로 2분 넘게 CONFIRMING이면 중간에 멈춘 것
@Component 
@RequiredArgsConstructor 
public class PaymentRecoveryScheduler {
    private final PaymentRepository paymentRepository;
    private final PaymentRecoveryService paymentRecoveryService;

    @Value ("${payment.stuck-minutes:2}")
    private int stuckMinutes;

    @Scheduled(fixedDelay = 60_000, initialDelay = 45_000)
    public void recoverStuckPayments(){
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(stuckMinutes);
        List<PaymentEntity> stuck = paymentRepository.findStuck(PaymentStatus.CONFIRMING, cutoff, PageRequest.of(0, 50));
        for(PaymentEntity payment : stuck){
            paymentRecoveryService.recover(payment.getId(), payment.getPgOrderId());
        }
    }
}
