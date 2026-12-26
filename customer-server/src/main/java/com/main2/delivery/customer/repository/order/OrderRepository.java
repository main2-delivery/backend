package com.main2.delivery.customer.repository.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.main2.delivery.customer.repository.delivery.GeoPoint;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;

import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<OrderEntity, Long>{
    // 같은 주문 키로 만든 주문 (있으면 중복 요청)
    Optional<OrderEntity> findByOrderKey(String orderKey);

    // 내 주문 목록 최신순 (가게를 같이 가져와서 N+1 방지)
    @EntityGraph (attributePaths = "store")
    Page<OrderEntity> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    // 내 주문 하나 (남의 주문이면 비어 있음)
    Optional<OrderEntity> findByIdAndUserId(Long orderId, Long userId);

    // 이 사람의 주문 하나 + 가게 (AI 상담 취소 버튼에 가게 이름을 쓰려고. open-in-view=false 라 가게를 같이 가져옴)
    @EntityGraph (attributePaths = "store")
    Optional<OrderEntity> findWithStoreByIdAndUserId(Long orderId, Long userId);

    // 진행 중인 내 주문 최신순 최대 5개 (AI 상담 챗봇, 가게를 같이 가져와서 N+1 방지)
    @EntityGraph (attributePaths = "store")
    List<OrderEntity> findTop5ByUserIdAndStatusInOrderByIdDesc(Long userId, Collection<OrderStatus> statuses);

    // 내 주문 최신순 최대 20개 (AI 상담 에이전트의 주문 내역 조회. "3일치 주문 내역" 같은 질문용)
    @EntityGraph (attributePaths = "store")
    List<OrderEntity> findTop20ByUserIdAndStatusInOrderByIdDesc(Long userId, Collection<OrderStatus> statuses);

    // 결제대기 주문만 만료로 (다른 상태면 0건)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OrderEntity o SET o.status = :expired WHERE o.id = :id AND o.status = :pending")
    int expireIfPaymentPending(@Param ("id") Long id, @Param("pending") OrderStatus pending,
                               @Param("expired") OrderStatus expired);

    // 리뷰 요청 대상: 이 상태이고 배달 완료 시각이 from~to 사이인 주문 (가게 이름이 필요해서 같이 가져옴)
    @EntityGraph (attributePaths = "store")
    List<OrderEntity> findByStatusAndCompletedAtBetween(OrderStatus status, LocalDateTime from, LocalDateTime to);

    // 주문 → 가게 번호만 (도착 예측 보정용, DUDU-41)
    @Query("SELECT o.store.id FROM OrderEntity o WHERE o.id = :orderId")
    Optional<Long> findStoreIdById(@Param("orderId") Long orderId);

    // 동적 배달팁 수요: 사각형 안 가게의 '로봇을 기다리는' 주문들의 가게 위치 (DUDU-62)
    // 로봇이 이미 배정된 주문(주문 상태는 COOKED 그대로)은 제외
    @Query("""
            select s.lat as lat, s.lng as lng
            from OrderEntity o join o.store s
            where o.status in :statuses
              and s.lat between :minLat and :maxLat
              and s.lng between :minLng and :maxLng
              and not exists (
                  select d.id from DeliveryEntity d where d.order = o and d.robot is not null)
            """)
    List<GeoPoint> findStorePointsWaitingRobot(@Param("statuses") List<OrderStatus> statuses,
                                               @Param("minLat") BigDecimal minLat, @Param("maxLat") BigDecimal maxLat,
                                               @Param("minLng") BigDecimal minLng, @Param("maxLng") BigDecimal maxLng);
}
