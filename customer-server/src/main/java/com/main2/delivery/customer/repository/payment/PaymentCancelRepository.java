package com.main2.delivery.customer.repository.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.PaymentCancelEntity;

public interface PaymentCancelRepository extends JpaRepository<PaymentCancelEntity, Long>{
    
}
