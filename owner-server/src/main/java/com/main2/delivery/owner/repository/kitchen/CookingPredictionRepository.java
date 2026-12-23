package com.main2.delivery.owner.repository.kitchen;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.CookingPredictionEntity;

// 주문별 조리 시간 예측·접수 기록 (DUDU-117). PK = order_id
public interface CookingPredictionRepository extends JpaRepository<CookingPredictionEntity, Long> {
}
