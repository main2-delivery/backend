package com.main2.delivery.customer.repository.payment;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.PaymentEntity;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long>{
    // 주문의 결제 (주문1건 = 결제1건)
    Optional<PaymentEntity> findByOrderId(Long orderId);
}
