package com.main2.delivery.owner.service.settlement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderSettlementEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.dto.order.OwnerSettlementEstimateDto;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.repository.settlement.OrderSettlementRepository;
import com.main2.delivery.owner.service.order.SettlementEstimator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 배달 완료된 주문의 정산 한 줄을 저장 (DUDU-114)
// 금액은 SettlementEstimator 와 같은 식, 주문마다 반올림 (실제 PG 정산도 건별)
@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementRecorder {

    private final OrderRepository orderRepository;
    private final OrderSettlementRepository settlementRepository;
    private final SettlementEstimator settlementEstimator;

    public void record(Long orderId) {
        // ① 이미 저장했으면 건너뜀 (같은 배달 완료 이벤트가 또 와도 한 줄만)
        if (settlementRepository.existsByOrderId(orderId)) {
            log.info("이미 정산 저장된 주문 orderId={}", orderId);
            return;
        }

        // ② 주문이 없거나 배달 완료가 아니면 저장 안 함
        OrderEntity order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.DELIVERED) {
            log.warn("배달 완료 주문이 아니라 정산 저장 안 함 orderId={}", orderId);
            return;
        }

        // ③ 금액 계산 (점주 부담 할인은 쿠폰 정책 전까지 0)
        int ownerDiscount = 0;
        OwnerSettlementEstimateDto fee = settlementEstimator.estimate(order.getMenuAmount(), ownerDiscount);

        // ④ 그때 요율과 금액을 박제
        OrderSettlementEntity settlement = OrderSettlementEntity.builder()
                .orderId(order.getId())
                .storeId(order.getStore().getId())
                .menuAmount(order.getMenuAmount())
                .ownerDiscount(ownerDiscount)
                .commissionRate(BigDecimal.valueOf(settlementEstimator.getCommissionRate()))
                .paymentFeeRate(BigDecimal.valueOf(settlementEstimator.getPaymentFeeRate()))
                .vatRate(BigDecimal.valueOf(settlementEstimator.getVatRate()))
                .commissionFee(Math.toIntExact(fee.getCommissionFee()))
                .paymentFee(Math.toIntExact(fee.getPaymentFee()))
                .vat(Math.toIntExact(fee.getVat()))
                .payoutAmount(Math.toIntExact(fee.getExpectedPayout()))
                .deliveredAt(order.getCompletedAt() != null ? order.getCompletedAt() : LocalDateTime.now())
                .build();

        // ⑤ 저장. 아주 짧은 순간에 같은 주문이 동시에 들어오면 DB 유일 조건이 두 번째를 막음 → 건너뜀
        try {
            settlementRepository.save(settlement);
            log.info("정산 저장 orderId={} 메뉴={} 입금예정={}", orderId, order.getMenuAmount(), fee.getExpectedPayout());
        } catch (DataIntegrityViolationException e) {
            log.info("동시에 들어온 같은 주문 정산 → 건너뜀 orderId={}", orderId);
        }
    }
}