package com.main2.delivery.owner.repository.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    // 가게의 진행 중 주문 (먼저 들어온 주문부터)
    List<OrderEntity> findByStoreIdAndStatusInOrderByIdAsc(Long storeId, Collection<OrderStatus> statuses);
}
