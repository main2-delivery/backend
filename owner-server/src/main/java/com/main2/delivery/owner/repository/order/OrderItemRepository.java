package com.main2.delivery.owner.repository.order;

import com.main2.delivery.core.entity.OrderItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItemEntity, Long> {

    List<OrderItemEntity> findByOrderId(Long orderId);

    // 여러 주문의 메뉴를 IN 쿼리 한 번으로
    List<OrderItemEntity> findByOrderIdIn(Collection<Long> orderIds);
}
