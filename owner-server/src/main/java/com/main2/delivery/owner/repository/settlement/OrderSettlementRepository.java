package com.main2.delivery.owner.repository.settlement;

import com.main2.delivery.core.entity.OrderSettlementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

// 주문 정산 내역 (DUDU-114). 배달 완료 주문당 한 줄
public interface OrderSettlementRepository extends JpaRepository<OrderSettlementEntity, Long> {

    // 이 주문의 정산이 이미 저장됐는지 (같은 배달 완료 이벤트가 두 번 와도 한 번만 저장)
    boolean existsByOrderId(Long orderId);
}