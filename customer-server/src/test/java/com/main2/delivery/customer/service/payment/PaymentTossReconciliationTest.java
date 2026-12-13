package com.main2.delivery.customer.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentReconciliationEntity;
import com.main2.delivery.core.entity.ReconciliationType;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;
import com.main2.delivery.customer.dto.payment.TossCheckTarget;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.payment.ReconciliationQueryRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// 토스 대사: 우리 DB와 토스 기록이 다르면 찾고, 토스 장애 때는 기존 불일치 기록을 지우지 않는지 (DUDU-103)
// 진짜 DB(도커 MySQL·Redis) 필요, 토스는 가짜. CI에서는 건너뜀
// 대사 스케줄러 전체가 아니라 테스트 결제만 토스 대사에 넣어서 확인 (로컬 DB의 다른 결제는 안 건드림)
@SpringBootTest(properties = "payment.reconcile-toss-enabled=false")   // 테스트 중 대사 API·스케줄러가 토스를 부르지 않게
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class PaymentTossReconciliationTest {

    @Autowired TossReconciler tossReconciler;
    @Autowired PaymentReconciliationRecorder paymentReconciliationRecorder;
    @Autowired ReconciliationQueryRepository reconciliationQueryRepository;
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
    private final List<String> pgOrderIds = new ArrayList<>();

    private Long consoleRefund, paidButExpired, bothCanceled, missingAtToss, neverPaid, tossDown;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userId = userRepository.save(UserEntity.builder()
                .loginId("toss-" + suffix)
                .phone("994" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .passwordHash("test")
                .name("토스대사테스트")
                .build()).getId();
        storeId = storeRepository.save(StoreEntity.builder()
                .storeName("토스 대사 테스트 가게")
                .address("토스 대사 테스트 주소")
                .lat(new BigDecimal("37.3418421"))
                .lng(new BigDecimal("126.6866293"))
                .build()).getId();

        // A. 우리는 DONE인데 토스는 전액 취소 (누가 토스 콘솔에서 직접 환불)
        consoleRefund = create(OrderStatus.DELIVERED, "DONE", AMOUNT);
        stub(consoleRefund, "CANCELED", 0);
        // B. 우리는 만료(미결제)인데 토스는 돈을 받아 둠 (가장 위험)
        paidButExpired = create(OrderStatus.PAYMENT_EXPIRED, "EXPIRED", AMOUNT);
        stub(paidButExpired, "DONE", AMOUNT);
        // C. 둘 다 전액 취소 (정상)
        bothCanceled = create(OrderStatus.CANCELED, "CANCELED", 0);
        stub(bothCanceled, "CANCELED", 0);
        // D. 우리는 DONE인데 토스에 기록 없음
        missingAtToss = create(OrderStatus.DELIVERED, "DONE", AMOUNT);
        stubNotFound(missingAtToss);
        // E. 우리도 실패, 토스도 기록 없음 (정상)
        neverPaid = create(OrderStatus.PAYMENT_PENDING, "FAILED", AMOUNT);
        stubNotFound(neverPaid);
        // F. 토스가 응답 없음 (확인 못 함)
        tossDown = create(OrderStatus.DELIVERED, "DONE", AMOUNT);
        when(tossPaymentsClient.getByOrderId(pgOf(tossDown))).thenThrow(new ResourceAccessException("Read timed out"));
    }

    @AfterEach
    void tearDown() {
        for (Long paymentId : paymentIds) {
            jdbcTemplate.update("DELETE FROM payment_reconciliation WHERE payment_id = ?", paymentId);
            jdbcTemplate.update("DELETE FROM payment_cancel WHERE payment_id = ?", paymentId);
            paymentRepository.deleteById(paymentId);
        }
        orderIds.forEach(orderRepository::deleteById);
        storeRepository.deleteById(storeId);
        userRepository.deleteById(userId);
        orderIds.clear();
        paymentIds.clear();
        pgOrderIds.clear();
    }

    @Test
    @DisplayName("1. 토스와 다른 3건만 불일치, 정상 2건은 통과, 토스 장애 1건은 '확인 못 함'")
    void detectsTossMismatch() {
        List<TossCheckTarget> targets = reconciliationQueryRepository.findTossTargets(LocalDateTime.now().minusHours(24))
                .stream().filter(t -> paymentIds.contains(t.paymentId())).toList();
        assertThat(targets).hasSize(6);   // 테스트 결제 6건 모두 토스 대사 대상

        TossCheckResult result = tossReconciler.check(targets);
        Map<Long, String> found = result.items().stream()
                .collect(Collectors.toMap(ReconciliationItem::getPaymentId, ReconciliationItem::getDetail));

        System.out.printf("[1. 토스 대사] 대상 6건 → 확인 %d건, 불일치 %d건, 확인 못 함 %d건%n",
                result.checkedCount(), found.size(), result.uncheckedPaymentIds().size());
        found.forEach((id, detail) -> System.out.printf("    불일치 paymentId=%d %s%n", id, detail));

        assertThat(found.keySet()).containsExactlyInAnyOrder(consoleRefund, paidButExpired, missingAtToss);
        assertThat(result.uncheckedPaymentIds()).containsExactly(tossDown);
        assertThat(result.checkedCount()).isEqualTo(5);
    }

    @Test
    @DisplayName("2. [After] 토스 장애로 확인 못 한 결제의 기존 불일치 기록은 해결 처리하지 않는다")
    void keepOpenWhenTossDown() {
        Long id = openTossMismatch(tossDown);   // 지난번 대사에서 발견된 토스 불일치

        // 이번 대사: 토스 장애로 확인 못 함 → 목록엔 안 나오지만 keep으로 넘김
        String key = PaymentReconciliationEntity.openKey(ReconciliationType.TOSS_MISMATCH, tossDown);
        paymentReconciliationRecorder.record(List.of(), LocalDateTime.now(), Set.of(key));

        String status = statusOf(id);
        System.out.printf("[2. After] 토스 장애 후 기존 토스 불일치 기록 상태=%s (잘못 해결 %d건)%n",
                status, "RESOLVED".equals(status) ? 1 : 0);
        assertThat(status).isEqualTo("OPEN");
    }

    @Test
    @DisplayName("3. [Before] keep 없이 기록하면 토스 장애 때 진짜 불일치가 해결로 사라진다")
    void wronglyResolvedWithoutKeep() {
        Long id = openTossMismatch(tossDown);

        paymentReconciliationRecorder.record(List.of(), LocalDateTime.now());   // 기존 방식

        String status = statusOf(id);
        System.out.printf("[3. Before] 토스 장애 후 기존 토스 불일치 기록 상태=%s (잘못 해결 %d건)%n",
                status, "RESOLVED".equals(status) ? 1 : 0);
        assertThat(status).isEqualTo("RESOLVED");   // keep이 없으면 이렇게 잘못 처리됨
    }

    // ---------- 도우미 ----------

    private Long create(OrderStatus orderStatus, String paymentStatus, int balance) {
        OrderEntity order = OrderEntity.builder()
                .orderKey("toss-" + UUID.randomUUID())
                .user(userRepository.getReferenceById(userId))
                .store(storeRepository.getReferenceById(storeId))
                .menuAmount(AMOUNT)
                .deliveryFee(0)
                .deliveryAddress("토스 대사 테스트 주소")
                .deliveryLat(new BigDecimal("37.3418421"))
                .deliveryLng(new BigDecimal("126.6866293"))
                .paymentMethod("CARD")
                .build();
        order.setStatus(orderStatus);
        Long orderId = orderRepository.save(order).getId();
        String pgOrderId = "DDIP-TOSS-" + UUID.randomUUID().toString().substring(0, 12);
        Long paymentId = paymentRepository.save(PaymentEntity.builder()
                .order(orderRepository.getReferenceById(orderId))
                .pgOrderId(pgOrderId)
                .amount(AMOUNT)
                .idempotencyKey(UUID.randomUUID().toString())
                .build()).getId();
        jdbcTemplate.update("UPDATE payment SET status = ?, balance_amount = ?, payment_key = ? WHERE payment_id = ?",
                paymentStatus, balance, "toss-key-" + UUID.randomUUID(), paymentId);
        orderIds.add(orderId);
        paymentIds.add(paymentId);
        pgOrderIds.add(pgOrderId);
        return paymentId;
    }

    private String pgOf(Long paymentId) {
        return pgOrderIds.get(paymentIds.indexOf(paymentId));
    }

    private void stub(Long paymentId, String tossStatus, int tossBalance) {
        String pg = pgOf(paymentId);
        when(tossPaymentsClient.getByOrderId(pg)).thenReturn(new TossConfirmResult(
                new TossPaymentResponse("key-" + pg, pg, tossStatus, AMOUNT, tossBalance,
                        "카드", "KRW", "2026-12-03T17:00:00+09:00", List.of()), "{}"));
    }

    private void stubNotFound(Long paymentId) {
        when(tossPaymentsClient.getByOrderId(pgOf(paymentId)))
                .thenThrow(new TossPaymentException(404, "NOT_FOUND_PAYMENT", "결제 없음", "{}"));
    }

    // 지난 대사에서 발견된 토스 불일치 기록(OPEN)을 만들어 둠
    private Long openTossMismatch(Long paymentId) {
        ReconciliationItem item = new ReconciliationItem(ReconciliationType.TOSS_MISMATCH,
                orderIds.get(paymentIds.indexOf(paymentId)), paymentId, "우리=DONE·잔액 22000, 토스=CANCELED·잔액 0");
        paymentReconciliationRecorder.record(List.of(item), LocalDateTime.now().minusDays(1));
        return jdbcTemplate.queryForObject(
                "SELECT reconciliation_id FROM payment_reconciliation WHERE payment_id = ? AND status = 'OPEN'", Long.class, paymentId);
    }

    private String statusOf(Long reconciliationId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM payment_reconciliation WHERE reconciliation_id = ?", String.class, reconciliationId);
    }
}