package com.main2.delivery.delivery.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;

public interface  DeliveryRepository extends JpaRepository<DeliveryEntity, Long>{

    boolean existsByOrderId(Long orderId);

    // 주문으로 배달 찾기 (주문,로봇을 같이 읽어 이벤트를 만들 때 추가 조회가 없게)
    @EntityGraph(attributePaths = {"order", "robot"})
    Optional<DeliveryEntity> findByOrderId(Long orderId);

    // 배차 대기열: 오래 기다린 순 ( #37 배차가 앞에서부터 꺼냄 )
    @EntityGraph(attributePaths = {"order"})
    List<DeliveryEntity> findByStatusOrderByCreatedAtAsc(DeliveryStatus status);

}
