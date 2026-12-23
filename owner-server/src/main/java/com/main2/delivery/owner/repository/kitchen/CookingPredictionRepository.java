package com.main2.delivery.owner.repository.kitchen;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.OrderStatus;

// 주문별 조리 시간 예측·접수 기록 (DUDU-117). PK = order_id
public interface CookingPredictionRepository extends JpaRepository<CookingPredictionEntity, Long> {

    // 서버 재시작 후 자동 처리 예약을 다시 걸 후보: 주문이 아직 이 상태 + 접수 기록·멈춤 없음 (DUDU-116)
    @Query("select p from CookingPredictionEntity p, OrderEntity o"
            + " where o.id = p.orderId and o.status = :status"
            + " and p.acceptedAt is null and p.autoHeldAt is null")
    List<CookingPredictionEntity> waiting(@Param("status") OrderStatus status);
}
