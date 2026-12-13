package com.main2.delivery.customer.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.ReconciliationAcknowledgeRequest;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;
import com.main2.delivery.customer.dto.payment.ReconciliationReport;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// 결제 대사가 7가지 불일치를 다 찾고, 스케줄러가 고친 건 해결로 기록하는지 (DUDU-103)
// 진짜 DB(도커 MySQL·Redis) 필요, 토스는 가짜. CI에서는 건너뜀
// 대사는 DB 전체를 보니까 테스트가 만든 결제만 골라서 확인
@SpringBootTest(properties = "payment.reconcile-toss-enabled=false")
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class PaymentReconciliationTest {

    @Autowired PaymentReconciliationService paymentReconciliationService;
    @Autowired PaymentRefundService paymentRefundService;
    @Autowired PaymentRecoveryService paymentRecoveryService;
    @Autowired PaymentRepository paymentRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @MockitoBean TossPaymentsClient tossPaymentsClient;   // 토스 대신 가짜

    private static final int AMOUNT = 22000;
    private Long userId;
    private Long storeId;
    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> paymentIds = new ArrayList<>();

    // 7가지 불일치 (결제 id)
    private Long refundMissing, refundGaveUp, confirmStuck, refundStuck, unpaidActive, refundedActive, balanceMismatch;
    private String confirmStuckPgOrderId;
    private Long refundStuckCancelId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userId = userRepository.save(UserEntity.builder()
                .loginId("recon-" + suffix)
                .phone("995" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .passwordHash("test")
                .name("대사테스트")
                .build()).getId();
        storeId = storeRepository.save(StoreEntity.builder()
                .storeName("대사 테스트 가게")
                .address("대사 테스트 주소")
                .lat(new BigDecimal("37.3418421"))
                .lng(new BigDecimal("126.6866293"))
                .build()).getId();

        // 1. 돈은 받았는데 주문 취소, 환불 없음
        refundMissing = create(OrderStatus.CANCELED, "DONE", AMOUNT);
        // 2. 위와 같은데 환불 3번 실패
        refundGaveUp = create(OrderStatus.CANCELED, "DONE", AMOUNT);
        for (int i = 0; i < 3; i++) insertCancel(refundGaveUp, "FAILED");
        // 3. 승인 중으로 15분째 멈춤
        confirmStuck = create(OrderStatus.PAYMENT_PENDING, "CONFIRMING", AMOUNT);
        confirmStuckPgOrderId = jdbcTemplate.queryForObject("SELECT pg_order_id FROM payment WHERE payment_id = ?", String.class, confirmStuck);
        // 4. 환불 요청으로 15분째 멈춤 (잔액은 이미 차감)
        refundStuck = create(OrderStatus.CANCELED, "DONE", 0);
        refundStuckCancelId = insertCancel(refundStuck, "REQUESTED");
        // 5. 결제 안 됐는데 주문은 접수됨
        unpaidActive = create(OrderStatus.ACCEPTED, "READY", AMOUNT);
        // 6. 전액 환불됐는데 주문은 배달 중
        refundedActive = create(OrderStatus.DELIVERING, "CANCELED", 0);
        insertCancel(refundedActive, "DONE");
        // 7. 잔액 장부 틀림 (환불 기록 없는데 잔액 10000)
        balanceMismatch = create(OrderStatus.DELIVERED, "DONE", 10000);

        // 가짜 토스: 환불 성공, 승인 조회는 "승인 기록 없음"
        when(tossPaymentsClient.cancel(anyString(), anyString(), anyInt(), anyString())).thenReturn(canceled());
        when(tossPaymentsClient.getByOrderId(anyString()))
                .thenThrow(new TossPaymentException(404, "NOT_FOUND_PAYMENT", "결제 없음", "{}"));
    }

    @AfterEach
    void tearDown() {
        for (Long paymentId : paymentIds) {
            jdbcTemplate.update("DELETE FROM payment_cancel WHERE payment_id = ?", paymentId);
            jdbcTemplate.update("DELETE FROM payment_reconciliation WHERE payment_id = ?", paymentId);
            paymentRepository.deleteById(paymentId);
        }
        orderIds.forEach(orderRepository::deleteById);
        storeRepository.deleteById(storeId);
        userRepository.deleteById(userId);
        orderIds.clear();
        paymentIds.clear();
    }

    @Test
    @DisplayName("1. 7가지 불일치를 종류까지 정확히 다 찾는다")
    void detectsAllTypes() {
        ReconciliationReport report = paymentReconciliationService.reconcile();
        Map<Long, String> found = ours(report);
        System.out.printf("[1. 대사] 테스트로 만든 불일치 7건 → 찾은 것 %d건 %s%n", found.size(), found.values());

        assertThat(found).containsExactlyInAnyOrderEntriesOf(Map.of(
                refundMissing, "REFUND_MISSING",
                refundGaveUp, "REFUND_GAVE_UP",
                confirmStuck, "CONFIRM_STUCK",
                refundStuck, "REFUND_STUCK",
                unpaidActive, "UNPAID_ORDER_ACTIVE",
                refundedActive, "REFUNDED_ORDER_ACTIVE",
                balanceMismatch, "BALANCE_MISMATCH"));
    }

    @Test
    @DisplayName("2. 스케줄러가 고친 3건은 다음 대사에서 RESOLVED, 사람이 볼 4건만 남는다")
    void resolvedAfterSchedulersFix() {
        paymentReconciliationService.reconcile();
        System.out.printf("[2. 복구 전] 기록 %s%n", recordCounts());

        // 자동 처리 대상만 각 스케줄러가 하는 일을 실행 (테스트 결제만)
        paymentRefundService.refundAll(orderIdOf(refundMissing), "환불 재시도: 주문 CANCELED");   // 환불 재시도 스케줄러 [2]
        paymentRecoveryService.recover(confirmStuck, confirmStuckPgOrderId);                      // 복구 스케줄러 (토스에 승인 기록 없음 → FAILED)
        paymentRefundService.retryRequested(refundStuckCancelId);                                 // 환불 재시도 스케줄러 [1]

        ReconciliationReport after = paymentReconciliationService.reconcile();
        Map<Long, String> remain = ours(after);
        System.out.printf("[2. 복구 후] 남은 불일치 %d건 %s, 기록 %s%n", remain.size(), remain.values(), recordCounts());

        assertThat(remain.keySet()).containsExactlyInAnyOrder(refundGaveUp, unpaidActive, refundedActive, balanceMismatch);
        assertThat(after.getItems().stream()
                .filter(i -> paymentIds.contains(i.getPaymentId()))
                .noneMatch(ReconciliationItem::isAutoFixable)).isTrue();   // 남은 건 전부 수동 확인 대상
        assertThat(recordCounts()).containsEntry("RESOLVED", 3L).containsEntry("OPEN", 4L);
    }

    @Test
    @DisplayName("3. 대사를 두 번 돌려도 기록은 7행, 확인 처리하면 ACKNOWLEDGED")
    void noDuplicateAndAcknowledge() {
        paymentReconciliationService.reconcile();
        paymentReconciliationService.reconcile();   // 같은 불일치가 또 나와도
        System.out.printf("[3. 대사 두 번] 기록 %s%n", recordCounts());
        assertThat(recordCounts()).containsEntry("OPEN", 7L);   // 14행이 아니라 7행

        Long id = jdbcTemplate.queryForObject(
                "SELECT reconciliation_id FROM payment_reconciliation WHERE payment_id = ? AND status = 'OPEN'", Long.class, refundGaveUp);
        ReconciliationAcknowledgeRequest req = new ReconciliationAcknowledgeRequest();
        req.setNote("토스 콘솔에서 수동 환불 예정");
        paymentReconciliationService.acknowledge(id, req);

        paymentReconciliationService.reconcile();   // 확인했어도 아직 불일치면 해결 아님
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM payment_reconciliation WHERE reconciliation_id = ?", String.class, id);
        System.out.printf("[3. 확인 처리 후 대사] 상태=%s, 기록 %s%n", status, recordCounts());
        assertThat(status).isEqualTo("ACKNOWLEDGED");
    }

    // ---------- 도우미 ----------

    // 주문 + 결제를 원하는 상태로 만들기 (주문·결제 모두 15분 전에 바뀐 것으로)
    private Long create(OrderStatus orderStatus, String paymentStatus, int balance) {
        OrderEntity order = OrderEntity.builder()
                .orderKey("recon-" + UUID.randomUUID())
                .user(userRepository.getReferenceById(userId))
                .store(storeRepository.getReferenceById(storeId))
                .menuAmount(AMOUNT)
                .deliveryFee(0)
                .deliveryAddress("대사 테스트 주소")
                .deliveryLat(new BigDecimal("37.3418421"))
                .deliveryLng(new BigDecimal("126.6866293"))
                .paymentMethod("CARD")
                .build();
        order.setStatus(orderStatus);
        Long orderId = orderRepository.save(order).getId();
        Long paymentId = paymentRepository.save(PaymentEntity.builder()
                .order(orderRepository.getReferenceById(orderId))
                .pgOrderId("DDIP-RECON-" + UUID.randomUUID().toString().substring(0, 12))
                .amount(AMOUNT)
                .idempotencyKey(UUID.randomUUID().toString())
                .build()).getId();
        jdbcTemplate.update("UPDATE payment SET status = ?, balance_amount = ?, payment_key = ?, "
                + "updated_at = NOW() - INTERVAL 15 MINUTE WHERE payment_id = ?",
                paymentStatus, balance, "recon-key-" + UUID.randomUUID(), paymentId);
        jdbcTemplate.update("UPDATE orders SET updated_at = NOW() - INTERVAL 15 MINUTE WHERE order_id = ?", orderId);
        orderIds.add(orderId);
        paymentIds.add(paymentId);
        return paymentId;
    }

    // 15분 전에 만들어진 환불 기록
    private Long insertCancel(Long paymentId, String status) {
        String key = "recon-cancel-" + UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO payment_cancel (payment_id, cancel_amount, cancel_reason, status, idempotency_key, created_at, updated_at) "
                + "VALUES (?, ?, '고객 취소: 테스트', ?, ?, NOW() - INTERVAL 15 MINUTE, NOW() - INTERVAL 15 MINUTE)",
                paymentId, AMOUNT, status, key);
        return jdbcTemplate.queryForObject("SELECT cancel_id FROM payment_cancel WHERE idempotency_key = ?", Long.class, key);
    }

    private Long orderIdOf(Long paymentId) {
        return orderIds.get(paymentIds.indexOf(paymentId));
    }

    // 대사 결과 중 테스트 결제만: 결제 id → 불일치 종류
    private Map<Long, String> ours(ReconciliationReport report) {
        return report.getItems().stream()
                .filter(i -> paymentIds.contains(i.getPaymentId()))
                .collect(Collectors.toMap(ReconciliationItem::getPaymentId, ReconciliationItem::getType));
    }

    // 테스트 결제의 대사 기록 상태별 개수
    private Map<String, Long> recordCounts() {
        String ids = paymentIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        return jdbcTemplate.queryForList(
                "SELECT status, COUNT(*) AS cnt FROM payment_reconciliation WHERE payment_id IN (" + ids + ") GROUP BY status")
                .stream().collect(Collectors.toMap(r -> (String) r.get("status"), r -> ((Number) r.get("cnt")).longValue()));
    }

    private TossConfirmResult canceled() {
        return new TossConfirmResult(new TossPaymentResponse("recon-key", "DDIP-RECON", "CANCELED", AMOUNT, 0,
                "카드", "KRW", "2026-12-03T15:00:00+09:00",
                List.of(new TossPaymentResponse.TossCancel("tx-recon", AMOUNT, "2026-12-03T15:01:00+09:00"))),
                "{\"fake\":\"canceled\"}");
    }
}