package com.main2.delivery.delivery.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.OrderEntity;

// 배달 서버가 주문을 읽고, 배달 단계에 맞춰 주문 상태를 바꿈 (COOKED → DELIVERING → DELIVERED, #8 표)
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    // 배달 만들 때 가게 좌표가 필요해서 가게를 같이 읽음
    @EntityGraph(attributePaths = {"store"})
    Optional<OrderEntity> findWithStoreById(Long orderId);

}
