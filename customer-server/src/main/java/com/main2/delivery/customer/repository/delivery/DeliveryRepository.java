package com.main2.delivery.customer.repository.delivery;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.DeliveryEntity;

// 추적 화면용 배달 조회 (배달 테이블은 배달 서버가 쓰고, 고객 서버는 읽기만)
public interface DeliveryRepository extends JpaRepository<DeliveryEntity, Long> {

    // 주문의 배달 + 로봇을 한 번에 (배차 전이면 robot은 null)
    @EntityGraph(attributePaths = "robot")
    Optional<DeliveryEntity> findByOrderId(Long orderId);
}