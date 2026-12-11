package com.main2.delivery.delivery.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.DispatchAttemptEntity;

// 배차 시도 이력 (#111)
public interface DispatchAttemptRepository extends JpaRepository<DispatchAttemptEntity, Long> {

    // 주문 하나의 배차 시도 목록 (시도한 순서대로)
    List<DispatchAttemptEntity> findByOrderIdOrderByIdAsc(Long orderId);
}