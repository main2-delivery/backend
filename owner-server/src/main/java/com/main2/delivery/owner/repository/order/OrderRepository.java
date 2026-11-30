package com.main2.delivery.owner.repository.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    // 가게의 진행 중 주문 (먼저 들어온 주문부터)
    List<OrderEntity> findByStoreIdAndStatusInOrderByIdAsc(Long storeId, Collection<OrderStatus> statuses);

    // 기간 주문 내역 (상태 전체)
    @Query("select o from OrderEntity o where o.store.id = :storeId and o.createdAt >= :start and o.createdAt < :end")
    Page<OrderEntity> findHistory(@Param("storeId") Long storeId,
                                  @Param("start") LocalDateTime start,
                                  @Param("end") LocalDateTime end,
                                  Pageable pageable);

    // 기간 주문 내역 (상태 하나) - 인덱스 idx_orders_store_status(store_id, status, created_at) 순서 그대로
    @Query("select o from OrderEntity o where o.store.id = :storeId and o.status = :status and o.createdAt >= :start and o.createdAt < :end")
    Page<OrderEntity> findHistoryByStatus(@Param("storeId") Long storeId,
                                          @Param("status") OrderStatus status,
                                          @Param("start") LocalDateTime start,
                                          @Param("end") LocalDateTime end,
                                          Pageable pageable);

    // 기간 안 상태별 주문 수·금액 합계 (한 번의 GROUP BY 로 오늘 요약 계산) → [상태, 주문 수, 금액 합계]
    @Query("select o.status, count(o), sum(o.totalPrice) from OrderEntity o"
            + " where o.store.id = :storeId and o.createdAt >= :start and o.createdAt < :end group by o.status")
    List<Object[]> sumByStatus(@Param("storeId") Long storeId,
                               @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);

    // 기간 안 시간대별 주문 수 → [시(0~23), 주문 수]
    @Query("select extract(hour from o.createdAt), count(o) from OrderEntity o"
            + " where o.store.id = :storeId and o.createdAt >= :start and o.createdAt < :end"
            + " group by extract(hour from o.createdAt)")
    List<Object[]> countByHour(@Param("storeId") Long storeId,
                               @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);

    // 기간 안 조리 완료된 주문의 접수·조리 완료 시각 → [acceptedAt, cookedAt] (평균 조리 시간 계산용)
    @Query("select o.acceptedAt, o.cookedAt from OrderEntity o"
            + " where o.store.id = :storeId and o.createdAt >= :start and o.createdAt < :end"
            + " and o.acceptedAt is not null and o.cookedAt is not null")
    List<Object[]> findCookTimes(@Param("storeId") Long storeId,
                                 @Param("start") LocalDateTime start,
                                 @Param("end") LocalDateTime end);
}
