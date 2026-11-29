package com.main2.delivery.owner.repository.order;

import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItemEntity, Long> {

    List<OrderItemEntity> findByOrderId(Long orderId);

    // 여러 주문의 메뉴를 IN 쿼리 한 번으로
    List<OrderItemEntity> findByOrderIdIn(Collection<Long> orderIds);

    // 기간 안 메뉴별 판매 수량·금액 (주어진 상태의 주문만, 많이 팔린 순) → [메뉴 이름, 수량 합, 금액 합]
    @Query("select i.menuName, sum(i.quantity), sum(i.unitPrice * i.quantity) from OrderItemEntity i"
            + " where i.order.store.id = :storeId and i.order.createdAt >= :start and i.order.createdAt < :end"
            + " and i.order.status in :statuses"
            + " group by i.menuName order by sum(i.quantity) desc")
    List<Object[]> sumByMenu(@Param("storeId") Long storeId,
                             @Param("start") LocalDateTime start,
                             @Param("end") LocalDateTime end,
                             @Param("statuses") Collection<OrderStatus> statuses);
}
