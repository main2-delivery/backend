package com.main2.delivery.customer.service.payment;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.PaymentReconciliationEntity;
import com.main2.delivery.core.entity.ReconciliationStatus;
import com.main2.delivery.core.entity.ReconciliationType;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;
import com.main2.delivery.customer.repository.payment.PaymentReconciliationRepository;

import lombok.RequiredArgsConstructor;

// 대사 결과 저장 (한 트랜잭션): 새로 발견 → 저장, 또 발견 → 갱신, 이번엔 없음 → 해결
@Component 
@RequiredArgsConstructor 
public class PaymentReconciliationRecorder {
    static final List<ReconciliationStatus> UNRESOLVED = List.of(ReconciliationStatus.OPEN, ReconciliationStatus.ACKNOWLEDGED);

    private final PaymentReconciliationRepository paymentReconciliationRepository;

    // 기존 호출용 (확인 못 한 건 없음)
    @Transactional
    public RecordResult record(List<ReconciliationItem> items, LocalDateTime now){
        return record(items, now, Set.of());
    }

    // keepOpenKeys: 이번에 확인하지 못한 불일치(토스 장애 등)는 안 나왔어도 해결로 처리하지 않음
    @Transactional 
    public RecordResult record(List<ReconciliationItem> items, LocalDateTime now, Set<String> keepOpenKeys){
        Set<String> found = new HashSet<>();
        int created = 0, ongoing = 0, resolved = 0;

        // [1] 이번에 찾은 불일치: 미해결 기록이 있으면 갱신, 없으면 새로 저장
        for(ReconciliationItem item : items){
            ReconciliationType type = ReconciliationType.valueOf(item.getType());
            String key = PaymentReconciliationEntity.openKey(type, item.getPaymentId());
            if(!found.add(key)){
                continue;   // 같은 결제-종류가 한번에 2번 나오면 한번만
            }
            Optional<PaymentReconciliationEntity> existing = paymentReconciliationRepository.findByOpenKey(key);
            if(existing.isPresent()){
                existing.get().seenAgain(item.getDetail(), now);
                ongoing++;
            }else{
                paymentReconciliationRepository.save(PaymentReconciliationEntity.builder()
                                        .type(type)
                                        .paymentId(item.getPaymentId())
                                        .orderId(item.getOrderId())
                                        .detail(item.getDetail())
                                        .detectedAt(now)
                                        .build());      
                created++;                 
            }
        }

        // [2] 미해결이었는데 이번엔 안 나옴 -> 해결
        for(PaymentReconciliationEntity record : paymentReconciliationRepository.findByStatusInOrderByDetectedAtAsc(UNRESOLVED)){
            if(!found.contains(record.getOpenKey()) && !keepOpenKeys.contains(record.getOpenKey())){
                record.resolve(now);
                resolved++;
            }
        }
        return new RecordResult(created, ongoing, resolved);
    }

    // 웹훅에서 불일치 1건만 기록 (다른 미해결 기록은 건드리지 않음: 해결 판단은 매일 대사가 함)
    @Transactional 
    public void recordOne(ReconciliationItem item, LocalDateTime now){
        ReconciliationType type = ReconciliationType.valueOf(item.getType());
        String key = PaymentReconciliationEntity.openKey(type, item.getPaymentId());
        Optional<PaymentReconciliationEntity> existing = paymentReconciliationRepository.findByOpenKey(key);
        if(existing.isPresent()){
            existing.get().seenAgain(item.getDetail(), now);
            return;
        }
        paymentReconciliationRepository.save(PaymentReconciliationEntity.builder()
                .type(type)
                .paymentId(item.getPaymentId())
                .orderId(item.getOrderId())
                .detail(item.getDetail())
                .detectedAt(now)
                .build());
    }
}
