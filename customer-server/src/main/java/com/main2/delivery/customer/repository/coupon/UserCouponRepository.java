package com.main2.delivery.customer.repository.coupon;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.CouponStatus;
import com.main2.delivery.core.entity.UserCouponEntity;

public interface UserCouponRepository extends JpaRepository<UserCouponEntity, Long> {

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    long countByEventId(Long eventId);

    // Redis 동기화용: 이 이벤트 쿠폰을 받은 사람들
    @Query("SELECT c.user.id FROM UserCouponEntity c WHERE c.event.id = :eventId")
    List<Long> findUserIdsByEventId(@Param("eventId") Long eventId);

    // 주문할 때: 내 쿠폰만 (이벤트 정보 같이)
    @Query("SELECT c FROM UserCouponEntity c JOIN FETCH c.event WHERE c.id = :couponId AND c.user.id = :userId")
    Optional<UserCouponEntity> findMine(@Param("couponId") Long couponId, @Param("userId") Long userId);

    // 쿠폰함: 내 쿠폰 전체 (이벤트 정보 같이, N+1 없음)
    @Query("SELECT c FROM UserCouponEntity c JOIN FETCH c.event WHERE c.user.id = :userId ORDER BY c.expiresAt")
    List<UserCouponEntity> findAllMine(@Param("userId") Long userId);

    // 사용: ISSUED이고 만료 전일 때만 USED (동시에 두 주문이 같은 쿠폰을 쓰면 하나만 1건)
    @Modifying
    @Query("UPDATE UserCouponEntity c SET c.status = :used, c.usedOrderId = :orderId, c.usedAt = :now "
            + "WHERE c.id = :couponId AND c.user.id = :userId AND c.status = :issued AND c.expiresAt > :now")
    int use(@Param("couponId") Long couponId, @Param("userId") Long userId, @Param("orderId") Long orderId,
            @Param("now") LocalDateTime now,
            @Param("issued") CouponStatus issued, @Param("used") CouponStatus used);

    // 복구: 이 주문에 쓴 쿠폰을 다시 ISSUED (두 번 불려도 한 번만)
    @Modifying
    @Query("UPDATE UserCouponEntity c SET c.status = :issued, c.usedOrderId = null, c.usedAt = null "
            + "WHERE c.usedOrderId = :orderId AND c.status = :used")
    int restoreByOrder(@Param("orderId") Long orderId,
            @Param("issued") CouponStatus issued, @Param("used") CouponStatus used);
}