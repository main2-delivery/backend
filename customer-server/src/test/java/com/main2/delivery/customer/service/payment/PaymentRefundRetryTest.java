package com.main2.delivery.customer.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentCancelStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentCancelRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// 환불이 중간에 멈추거나 실패해도 결국 끝나는지 확인 (DUDU-103)
// 진짜 DB(도커 MySQL·Redis) 필요, 토스는 가짜. CI에서는 건너뜀
// 스케줄러를 통째로 돌리면 로컬 DB의 다른 주문까지 가짜 토스로 환불되니, 조회 쿼리에 잡히는지 확인 후 테스트 결제만 재시도
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class PaymentRefundRetryTest {

    @Autowired PaymentRefundService paymentRefundService;
    @Autowired PaymentRefunder paymentRefunder;
    @Autowired PaymentRepository paymentRepository;
    @Autowired PaymentCancelRepository paymentCancelRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @MockitoBean TossPaymentsClient tossPaymentsClient;   // 토스 대신 가짜

    private static final int AMOUNT = 22000;
    private static final String PAYMENT_KEY = "retry-payment-key";
    private static final List<OrderStatus> REFUND_ORDER_STATUSES =
            List.of(OrderStatus.CANCELED, OrderStatus.REJECTED, OrderStatus.PAYMENT_EXPIRED);
    private Long userId;
    private Long storeId;
    private Long orderId;
    private Long paymentId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userId = userRepository.save(UserEntity.builder()
                .loginId("retry-" + suffix)
                .phone("996" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .passwordHash("test")
                .name("환불재시도테스트")
                .build()).getId();
        storeId = storeRepository.save(StoreEntity.builder()
                .storeName("환불 재시도 테스트 가게")
                .address("환불 재시도 테스트 주소")
                .lat(new BigDecimal("37.3418421"))
                .lng(new BigDecimal("126.6866293"))
                .build()).getId();
        OrderEntity order = OrderEntity.builder()
                .orderKey("retry-" + UUID.randomUUID())
                .user(userRepository.getReferenceById(userId))
                .store(storeRepository.getReferenceById(storeId))
                .menuAmount(AMOUNT)
                .deliveryFee(0)
                .deliveryAddress("환불 재시도 테스트 주소")
                .deliveryLat(new BigDecimal("37.3418421"))
                .deliveryLng(new BigDecimal("126.6866293"))
                .paymentMethod("CARD")
                .build();
        order.setStatus(OrderStatus.CANCELED);   // 고객이 취소한 주문
        orderId = orderRepository.save(order).getId();
        paymentId = paymentRepository.save(PaymentEntity.builder()
                .order(orderRepository.getReferenceById(orderId))
                .pgOrderId("DDIP-RETRY-" + suffix)
                .amount(AMOUNT)
                .idempotencyKey(UUID.randomUUID().toString())
                .build()).getId();

        // 승인된 결제(DONE, 잔액 22000) + 취소된 지 5분 지난 주문
        jdbcTemplate.update("UPDATE payment SET status = 'DONE', payment_key = ?, balance_amount = ? WHERE payment_id = ?",
                PAYMENT_KEY, AMOUNT, paymentId);
        jdbcTemplate.update("UPDATE orders SET updated_at = NOW() - INTERVAL 5 MINUTE WHERE order_id = ?", orderId);

        // 가짜 토스: 환불 성공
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
    @DisplayName("1. 응답 없이 멈춘 환불(REQUESTED)은 같은 멱등키로 다시 요청해 끝낸다")
    void retryStuckRequested() {
        // 장애: 잔액은 차감됐는데 토스 응답을 못 받아 5분째 REQUESTED
        String key = "stuck-" + UUID.randomUUID();
        setBalance(0);
        Long cancelId = insertCancel(PaymentCancelStatus.REQUESTED, key);
        report("1. 멈춘 환불 - 재시도 전");

        List<Long> stuck = paymentCancelRepository.findStuck(PaymentCancelStatus.REQUESTED, cutoff(), Pageable.unpaged())
                .stream().map(PaymentCancelEntity::getId).toList();
        assertThat(stuck).contains(cancelId);            // 스케줄러 조회에 잡힘
        paymentRefundService.retryRequested(cancelId);

        report("1. 멈춘 환불 - 재시도 후");
        verify(tossPaymentsClient).cancel(eq(PAYMENT_KEY), anyString(), eq(AMOUNT), eq(key));   // 같은 멱등키 → 두 번 환불 안 됨
        assertRefunded();
    }

    @Test
    @DisplayName("2. 토스가 거절한 환불(FAILED)은 재시도 대상으로 잡혀 다시 환불된다")
    void retryAfterFailure() {
        insertCancel(PaymentCancelStatus.FAILED, "failed-" + UUID.randomUUID());   // 1번 실패, 잔액은 되돌려진 상태
        report("2. 환불 실패 - 재시도 전");

        assertThat(refundNeeded()).contains(paymentId);  // 스케줄러 조회에 잡힘
        paymentRefundService.refundAll(orderId, "환불 재시도: 주문 CANCELED");

        report("2. 환불 실패 - 재시도 후");
        assertRefunded();
    }

    @Test
    @DisplayName("3. 3번 실패한 환불은 더 이상 재시도하지 않는다 (사람이 확인)")
    void stopAfterMaxAttempts() {
        for (int i = 0; i < 3; i++) {
            insertCancel(PaymentCancelStatus.FAILED, "failed-" + i + "-" + UUID.randomUUID());
        }

        assertThat(refundNeeded()).doesNotContain(paymentId);
        report("3. 3번 실패");
        assertThat(cancelCalls()).isZero();
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.DONE);
    }

    @Test
    @DisplayName("4. 실패 기록이 두 번 와도 잔액은 한 번만 되돌린다")
    void noDoubleRestore() {
        String key = "double-" + UUID.randomUUID();
        setBalance(0);
        Long cancelId = insertCancel(PaymentCancelStatus.REQUESTED, key);
        RefundTarget target = new RefundTarget(cancelId, paymentId, PAYMENT_KEY, AMOUNT, key, "테스트");

        paymentRefunder.fail(target, "{}");
        paymentRefunder.fail(target, "{}");   // 같은 실패가 한 번 더 기록돼도

        Integer balance = jdbcTemplate.queryForObject(
                "SELECT balance_amount FROM payment WHERE payment_id = ?", Integer.class, paymentId);
        System.out.printf("[4. 실패 두 번] 잔액=%d (정상 %d) → 잔액 오류 %d건%n", balance, AMOUNT, balance == AMOUNT ? 0 : 1);
        assertThat(balance).isEqualTo(AMOUNT);
    }

    // ---------- 도우미 ----------

    private LocalDateTime cutoff() {
        return LocalDateTime.now().minusMinutes(2);
    }

    private List<Long> refundNeeded() {
        return paymentRepository.findRefundNeeded(PaymentStatus.DONE, REFUND_ORDER_STATUSES,
                        PaymentCancelStatus.REQUESTED, PaymentCancelStatus.FAILED, 3L, cutoff(), Pageable.unpaged())
                .stream().map(PaymentEntity::getId).toList();
    }

    private void setBalance(int balance) {
        jdbcTemplate.update("UPDATE payment SET balance_amount = ? WHERE payment_id = ?", balance, paymentId);
    }

    // 5분 전에 만들어진 환불 기록
    private Long insertCancel(PaymentCancelStatus status, String key) {
        jdbcTemplate.update("INSERT INTO payment_cancel (payment_id, cancel_amount, cancel_reason, status, idempotency_key, created_at, updated_at) "
                + "VALUES (?, ?, '고객 취소: 테스트', ?, ?, NOW() - INTERVAL 5 MINUTE, NOW() - INTERVAL 5 MINUTE)",
                paymentId, AMOUNT, status.name(), key);
        return jdbcTemplate.queryForObject("SELECT cancel_id FROM payment_cancel WHERE idempotency_key = ?", Long.class, key);
    }

    // 주문은 취소됐는데 결제가 CANCELED가 아니면 "환불 안 끝남" 1건
    private void report(String title) {
        PaymentEntity payment = paymentRepository.findById(paymentId).orElseThrow();
        Integer done = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_cancel WHERE payment_id = ? AND status = 'DONE'", Integer.class, paymentId);
        boolean unfinished = payment.getStatus() != PaymentStatus.CANCELED;
        System.out.printf("[%s] 결제=%s, 잔액=%d, 환불 완료 기록=%d, 토스 환불 호출=%d → 환불 안 끝남 %d건%n",
                title, payment.getStatus(), payment.getBalanceAmount(), done, cancelCalls(), unfinished ? 1 : 0);
    }

    private void assertRefunded() {
        PaymentEntity payment = paymentRepository.findById(paymentId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELED);
        assertThat(payment.getBalanceAmount()).isZero();
        Integer done = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_cancel WHERE payment_id = ? AND status = 'DONE'", Integer.class, paymentId);
        assertThat(done).isEqualTo(1);
        assertThat(cancelCalls()).isEqualTo(1);   // 환불은 딱 한 번
    }

    private long cancelCalls() {
        return mockingDetails(tossPaymentsClient).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("cancel")).count();
    }

    private TossConfirmResult canceled() {
        return new TossConfirmResult(new TossPaymentResponse(PAYMENT_KEY, "DDIP-RETRY", "CANCELED", AMOUNT, 0,
                "카드", "KRW", "2026-12-03T10:00:00+09:00",
                List.of(new TossPaymentResponse.TossCancel("tx-retry", AMOUNT, "2026-12-03T10:01:00+09:00"))),
                "{\"fake\":\"canceled\"}");
    }
}