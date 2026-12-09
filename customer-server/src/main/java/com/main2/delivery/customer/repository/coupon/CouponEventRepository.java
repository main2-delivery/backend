package com.main2.delivery.customer.repository.coupon;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.CouponEventEntity;

public interface CouponEventRepository extends JpaRepository<CouponEventEntity, Long>{
    // DB 발급 수 +1(한도를 넘으면 0건 -> 발급 실패). Redis가 먼저 막지만 DB도 한 번 더 지킴
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE CouponEventEntity e SET e.issuedCount = e.issuedCount + 1 "
            + "WHERE e.id = :id AND e.issuedCount < e.totalQuantity")
    int increaseIssued(@Param ("id") Long id);
}
