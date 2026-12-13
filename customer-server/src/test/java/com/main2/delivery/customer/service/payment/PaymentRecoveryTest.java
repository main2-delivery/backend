package com.main2.delivery.customer.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.PaymentConfirmRequest;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// 장애를 넣어 "돈은 나갔는데 주문이 없는" 상태가 남는지 확인 (DUDU-103)
// 진짜 DB(도커 MySQL·Redis) 필요, 토스는 가짜. CI에서는 건너뜀
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class PaymentRecoveryTest {

    @Autowired PaymentService paymentService;
    @Autowired PaymentRecoveryScheduler paymentRecoveryScheduler;
    @Autowired PaymentRepository paymentRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired TransactionTemplate transactionTemplate;

    @MockitoBean TossPaymentsClient tossPaymentsClient;      // 토스 대신 가짜
    @MockitoSpyBean PaymentConfirmer paymentConfirmer;       // 확정 단계에 장애를 넣으려고

    private static final int AMOUNT = 22000;
    private static final String PAYMENT_KEY = "test-payment-key";
    private Long userId;
    private Long storeId;
    private Long orderId;
    private Long paymentId;
    private String pgOrderId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userId = userRepository.save(UserEntity.builder()
                .loginId("recover-" + suffix)
                .phone("997" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .passwordHash("test")
                .name("복구테스트")
                .build()).getId();
        storeId = storeRepository.save(StoreEntity.builder()
                .storeName("복구 테스트 가게")
                .address("복구 테스트 주소")
                .lat(new BigDecimal("37.3418421"))
                .lng(new BigDecimal("126.6866293"))
                .build()).getId();
        OrderEntity order = OrderEntity.builder()
                .orderKey("recover-" + UUID.randomUUID())
                .user(userRepository.getReferenceById(userId))
                .store(storeRepository.getReferenceById(storeId))
                .menuAmount(AMOUNT)
                .deliveryFee(0)
                .deliveryAddress("복구 테스트 주소")
                .deliveryLat(new BigDecimal("37.3418421"))
                .deliveryLng(new BigDecimal("126.6866293"))
                .paymentMethod("CARD")
                .build();
        order.setStatus(OrderStatus.PAYMENT_PENDING);
        orderId = orderRepository.save(order).getId();
        pgOrderId = "DDIP-RECOVER-" + suffix;
        paymentId = paymentRepository.save(PaymentEntity.builder()
                .order(orderRepository.getReferenceById(orderId))
                .pgOrderId(pgOrderId)
                .amount(AMOUNT)
                .idempotencyKey(UUID.randomUUID().toString())
                .build()).getId();

        // 가짜 토스: 승인은 성공(DONE), 환불도 성공(CANCELED)
        when(tossPaymentsClient.confirm(anyString(), anyString(), anyInt(), anyString())).thenReturn(done());
        when(tossPaymentsClient.cancel(anyString(), anyString(), anyInt(), anyString())).thenReturn(canceled());
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM payment_cancel WHERE payment_id = ?", paymentId);
        paymentRepository.deleteById(paymentId);
        orderRepository.deleteById(orderId);
        storeRepository.deleteById(storeId);
        userRepository.deleteById(userId);
    }

    @Test
    @DisplayName("1. 토스 승인 후 DB 확정이 실패하면 바로 보상 취소된다")
    void compensateWhenCompleteFails() {
        // 장애: 확정 트랜잭션이 예외 (DB 장애 흉내)
        doThrow(new RuntimeException("DB 장애 흉내")).when(paymentConfirmer).complete(any(), any());

        PaymentConfirmRequest req = new PaymentConfirmRequest();
        req.setPaymentKey(PAYMENT_KEY);
        req.setOrderId(pgOrderId);
        req.setAmount(AMOUNT);
        assertThatThrownBy(() -> paymentService.confirm(userId, req)).isInstanceOf(BusinessException.class);

        report("1. DB 확정 실패");
        assertRecovered();
    }

    @Test
    @DisplayName("2. 승인 직후 서버가 죽어 CONFIRMING으로 멈추면, 복구 스케줄러가 토스 조회 후 환불한다")
    void recoverAfterServerDown() {
        // 장애: 토스 승인은 됐는데 확정 전에 서버가 죽은 상태 = 5분째 CONFIRMING
        stuckConfirming();
        when(tossPaymentsClient.getByOrderId(pgOrderId)).thenReturn(done());
        report("2. 서버 죽음 - 복구 전");

        paymentRecoveryScheduler.recoverStuckPayments();   // 재시작 후 스케줄러 1회

        report("2. 서버 죽음 - 복구 후");
        assertRecovered();
    }

    @Test
    @DisplayName("3. 멈춘 결제가 토스에 승인 기록이 없으면 환불 없이 FAILED가 된다")
    void notApprovedBecomesFailed() {
        stuckConfirming();
        when(tossPaymentsClient.getByOrderId(pgOrderId))
                .thenThrow(new TossPaymentException(404, "NOT_FOUND_PAYMENT", "결제 없음", "{}"));

        paymentRecoveryScheduler.recoverStuckPayments();

        report("3. 승인 기록 없음");
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(cancelCalls()).isZero();   // 돈이 안 나갔으니 환불도 안 함
    }

    // 승인 요청 중 멈춘 결제를 DB로 재현 (CONFIRMING으로 바뀐 지 5분)
    private void stuckConfirming() {
        transactionTemplate.executeWithoutResult(status -> paymentRepository.markConfirming(paymentId));
        jdbcTemplate.update("UPDATE payment SET updated_at = NOW() - INTERVAL 5 MINUTE WHERE payment_id = ?", paymentId);
    }

    // 돈은 나갔는데(토스 DONE) 주문이 확정 안 됐고 환불도 안 됐으면 불일치 1건
    private void report(String title) {
        PaymentEntity payment = paymentRepository.findById(paymentId).orElseThrow();
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        Integer refunded = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_cancel WHERE payment_id = ? AND status = 'DONE'", Integer.class, paymentId);
        boolean moneyTaken = payment.getStatus() == PaymentStatus.CONFIRMING || payment.getStatus() == PaymentStatus.DONE;
        boolean mismatch = moneyTaken && order.getStatus() == OrderStatus.PAYMENT_PENDING && refunded == 0;
        System.out.printf("[%s] 결제=%s, 주문=%s, 토스 환불 호출=%d, 환불 기록=%d → 불일치 %d건%n",
                title, payment.getStatus(), order.getStatus(), cancelCalls(), refunded, mismatch ? 1 : 0);
    }

    private void assertRecovered() {
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.CANCELED);
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.PAYMENT_EXPIRED);
        assertThat(cancelCalls()).isEqualTo(1);   // 환불은 딱 한 번
    }

    private long cancelCalls() {
        return mockingDetails(tossPaymentsClient).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("cancel")).count();
    }

    private TossConfirmResult done() {
        return new TossConfirmResult(new TossPaymentResponse(PAYMENT_KEY, pgOrderId, "DONE", AMOUNT, AMOUNT,
                "카드", "KRW", "2026-12-02T17:00:00+09:00", List.of()), "{\"fake\":\"done\"}");
    }

    private TossConfirmResult canceled() {
        return new TossConfirmResult(new TossPaymentResponse(PAYMENT_KEY, pgOrderId, "CANCELED", AMOUNT, 0,
                "카드", "KRW", "2026-12-02T17:00:00+09:00",
                List.of(new TossPaymentResponse.TossCancel("tx-test", AMOUNT, "2026-12-02T17:01:00+09:00"))),
                "{\"fake\":\"canceled\"}");
    }
}