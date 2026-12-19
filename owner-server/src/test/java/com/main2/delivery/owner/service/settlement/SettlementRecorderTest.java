package com.main2.delivery.owner.service.settlement;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderSettlementEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.repository.settlement.OrderSettlementRepository;
import com.main2.delivery.owner.service.order.SettlementEstimator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 배달 완료 주문의 정산 한 줄 저장 (DUDU-114): 금액·요율 박제, 중복·잘못된 주문은 건너뜀
@ExtendWith(MockitoExtension.class)
class SettlementRecorderTest {

    @Mock OrderRepository orderRepository;
    @Mock OrderSettlementRepository settlementRepository;
    @Spy SettlementEstimator settlementEstimator = new SettlementEstimator(0.068, 0.03, 0.10);
    @InjectMocks SettlementRecorder recorder;

    private static final LocalDateTime DELIVERED_AT = LocalDateTime.of(2026, 12, 18, 19, 30);

    private OrderEntity deliveredOrder(int menuAmount) {
        StoreEntity store = mock(StoreEntity.class);
        given(store.getId()).willReturn(20L);
        OrderEntity order = mock(OrderEntity.class);
        given(order.getId()).willReturn(10L);
        given(order.getStore()).willReturn(store);
        given(order.getStatus()).willReturn(OrderStatus.DELIVERED);
        given(order.getMenuAmount()).willReturn(menuAmount);
        given(order.getCompletedAt()).willReturn(DELIVERED_AT);
        return order;
    }

    @Test
    @DisplayName("배달 완료 주문이면 금액과 그때 요율을 그대로 저장한다 (120,000 → 입금 107,064)")
    void recordsAmountsAndRates() {
        OrderEntity order = deliveredOrder(120_000);
        given(settlementRepository.existsByOrderId(10L)).willReturn(false);
        given(orderRepository.findById(10L)).willReturn(Optional.of(order));

        recorder.record(10L);

        ArgumentCaptor<OrderSettlementEntity> saved = ArgumentCaptor.forClass(OrderSettlementEntity.class);
        verify(settlementRepository).save(saved.capture());
        OrderSettlementEntity s = saved.getValue();
        assertThat(s.getOrderId()).isEqualTo(10L);
        assertThat(s.getStoreId()).isEqualTo(20L);
        assertThat(s.getMenuAmount()).isEqualTo(120_000);
        assertThat(s.getOwnerDiscount()).isZero();
        assertThat(s.getCommissionFee()).isEqualTo(8_160);
        assertThat(s.getPaymentFee()).isEqualTo(3_600);
        assertThat(s.getVat()).isEqualTo(1_176);
        assertThat(s.getPayoutAmount()).isEqualTo(107_064);
        assertThat(s.getCommissionRate()).isEqualByComparingTo(new BigDecimal("0.068"));
        assertThat(s.getPaymentFeeRate()).isEqualByComparingTo(new BigDecimal("0.03"));
        assertThat(s.getVatRate()).isEqualByComparingTo(new BigDecimal("0.10"));
        assertThat(s.getDeliveredAt()).isEqualTo(DELIVERED_AT);
    }

    @Test
    @DisplayName("이미 저장한 주문이면 다시 저장하지 않는다")
    void skipsWhenAlreadyRecorded() {
        given(settlementRepository.existsByOrderId(10L)).willReturn(true);

        recorder.record(10L);

        verify(orderRepository, never()).findById(any());
        verify(settlementRepository, never()).save(any());
    }

    @Test
    @DisplayName("배달 완료가 아닌 주문은 저장하지 않는다")
    void skipsWhenNotDelivered() {
        OrderEntity order = mock(OrderEntity.class);
        given(order.getStatus()).willReturn(OrderStatus.DELIVERING);
        given(settlementRepository.existsByOrderId(10L)).willReturn(false);
        given(orderRepository.findById(10L)).willReturn(Optional.of(order));

        recorder.record(10L);

        verify(settlementRepository, never()).save(any());
    }

    @Test
    @DisplayName("없는 주문은 저장하지 않는다")
    void skipsWhenOrderMissing() {
        given(settlementRepository.existsByOrderId(10L)).willReturn(false);
        given(orderRepository.findById(10L)).willReturn(Optional.empty());

        recorder.record(10L);

        verify(settlementRepository, never()).save(any());
    }

    @Test
    @DisplayName("동시에 같은 주문이 들어와 유일 조건에 막히면 예외 없이 건너뛴다")
    void skipsOnUniqueViolation() {
        OrderEntity order = deliveredOrder(20_000);
        given(settlementRepository.existsByOrderId(10L)).willReturn(false);
        given(orderRepository.findById(10L)).willReturn(Optional.of(order));
        given(settlementRepository.save(any())).willThrow(new DataIntegrityViolationException("uk_settlement_order"));

        assertThatCode(() -> recorder.record(10L)).doesNotThrowAnyException();
    }
}
