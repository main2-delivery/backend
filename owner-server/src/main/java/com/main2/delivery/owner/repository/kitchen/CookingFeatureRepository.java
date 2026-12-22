package com.main2.delivery.owner.repository.kitchen;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;

// 조리 시간 예측 입력값 계산용 조회 (DUDU-118). 읽기 전용이라 저장 메서드가 없는 Repository 를 씀
public interface CookingFeatureRepository extends Repository<OrderEntity, Long> {

    // 가게 최근 완료 주문의 조리 시간(가상 분) = (조리 완료 - 접수) × 접수 때 배속. 기록이 없는 옛 주문은 배속 1
    @Query(value = "select timestampdiff(microsecond, o.accepted_at, o.cooked_at) / 60000000 * coalesce(cp.sim_speed, 1)"
            + " from orders o left join cooking_prediction cp on cp.order_id = o.order_id"
            + " where o.store_id = :storeId and o.accepted_at is not null and o.cooked_at > o.accepted_at and o.cooked_at < :cookedBefore"
            + " order by o.cooked_at desc limit :size", nativeQuery = true)
    List<Number> recentStoreMinutes(@Param("storeId") Long storeId, @Param("cookedBefore") LocalDateTime before, @Param("size") int size);

    // 같은 카테고리 가게들의 최근 완료 주문 조리 시간(가상 분)
    @Query(value = "select timestampdiff(microsecond, o.accepted_at, o.cooked_at) / 60000000 * coalesce(cp.sim_speed, 1)"
            + " from orders o join store s on s.store_id = o.store_id"
            + " left join cooking_prediction cp on cp.order_id = o.order_id"
            + " where s.category_id = :categoryId and o.accepted_at is not null and o.cooked_at > o.accepted_at and o.cooked_at < :cookedBefore"
            + " order by o.cooked_at desc limit :size", nativeQuery = true)
    List<Number> recentCategoryMinutes(@Param("categoryId") Long categoryId, @Param("cookedBefore") LocalDateTime before, @Param("size") int size);

    // 가게의 상태별 주문 수 (조리 중·접수 대기). 지금 주문은 빼고 셈
    @Query("select count(o) from OrderEntity o where o.store.id = :storeId and o.status in :statuses and o.id <> :exceptOrderId")
    long countStoreOrders(@Param("storeId") Long storeId, @Param("statuses") Collection<OrderStatus> statuses,
            @Param("exceptOrderId") Long exceptOrderId);

    // 가게에 [from, to) 사이 들어온 주문 수 (최근 10분 주문 수)
    @Query("select count(o) from OrderEntity o where o.store.id = :storeId and o.createdAt >= :from and o.createdAt < :to")
    long countStoreOrdersCreated(@Param("storeId") Long storeId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
