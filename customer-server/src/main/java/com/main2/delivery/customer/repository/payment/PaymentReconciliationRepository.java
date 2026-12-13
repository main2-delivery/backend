package com.main2.delivery.customer.repository.payment;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.PaymentReconciliationEntity;
import com.main2.delivery.core.entity.ReconciliationStatus;

public interface PaymentReconciliationRepository extends JpaRepository<PaymentReconciliationEntity, Long> {

    // 미해결 기록 중 같은 불일치 (open_key는 미해결일 때만 있음)
    Optional<PaymentReconciliationEntity> findByOpenKey(String openKey);

    // 미해결 목록 (오래된 순)
    List<PaymentReconciliationEntity> findByStatusInOrderByDetectedAtAsc(List<ReconciliationStatus> statuses);
}