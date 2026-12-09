package com.main2.delivery.customer.repository.coupon;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.UserCouponEntity;

public interface UserCouponRepository extends JpaRepository<UserCouponEntity, Long> {

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    long countByEventId(Long eventId);

    // Redis 동기화용: 이 이벤트 쿠폰을 받은 사람들
    @Query("SELECT c.user.id FROM UserCouponEntity c WHERE c.event.id = :eventId")
    List<Long> findUserIdsByEventId(@Param("eventId") Long eventId);
}