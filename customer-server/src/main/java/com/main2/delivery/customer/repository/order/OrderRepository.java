package com.main2.delivery.customer.repository.order;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;

import io.lettuce.core.dynamic.annotation.Param;

public interface OrderRepository extends JpaRepository<OrderEntity, Long>{
    // 같은 주문 키로 만든 주문 (있으면 중복 요청)
    Optional<OrderEntity> findByOrderKey(String orderKey);

    // 내 주문 목록 최신순 (가게를 같이 가져와서 N+1 방지)
    @EntityGraph (attributePaths = "store")
    Page<OrderEntity> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    // 내 주문 하나 (남의 주문이면 비어 있음)
    Optional<OrderEntity> findByIdAndUserId(Long orderId, Long userId);

    // 결제대기 주문만 만료로 (다른 상태면 0건)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OrderEntity o SET o.status = :expired WHERE o.id = :id AND o.status = :pending")
    int expireIfPaymentPending(@Param ("id") Long id, @Param("pending") OrderStatus pending,
                               @Param("expired") OrderStatus expired);
}
