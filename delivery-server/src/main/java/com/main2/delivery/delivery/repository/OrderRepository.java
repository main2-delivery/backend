package com.main2.delivery.delivery.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;

// 배달 서버가 주문을 읽고, 배달 단계에 맞춰 주문 상태를 바꿈 (COOKED → DELIVERING → DELIVERED, #8 표)
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    // 배달 만들 때 가게 좌표가 필요해서 가게를 같이 읽음
    @EntityGraph(attributePaths = {"store"})
    Optional<OrderEntity> findWithStoreById(Long orderId);

    // 조리 완료인데 배달이 없는 주문 번호 = 조리 완료 이벤트를 놓친 주문 (#110 복구용)
    // 방금 조리 완료된 주문은 이벤트가 오는 중일 수 있어서 before 이전 것만
    @Query("select o.id from OrderEntity o"
            + " where o.status = :status and o.cookedAt < :before"
            + " and not exists (select d.id from DeliveryEntity d where d.order = o)")
    List<Long> findCookedWithoutDelivery(@Param("status") OrderStatus status, @Param("before") LocalDateTime before);
}