package com.main2.delivery.customer.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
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

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentException;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.TossCheckTarget;
import com.main2.delivery.customer.dto.payment.TossWebhookEvent;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// 토스 웹훅: 본문은 믿지 않고 토스에 재조회해서 반영하는지 (DUDU-103)
// 진짜 DB(도커 MySQL·Redis) 필요, 토스는 가짜. CI에서는 건너뜀
@SpringBootTest(properties = "payment.reconcile-toss-enabled=false")
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class TossWebhookTest {

    @Autowired TossWebhookService tossWebhookService;
    @Autowired TossReconciler tossReconciler;
    @Autowired PaymentRepository paymentRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @MockitoBean TossPaymentsClient tossPaymentsClient;   // 토스 대신 가짜

    private static final int AMOUNT = 22000;
    private static final String CHANGED = "PAYMENT_STATUS_CHANGED";
    private Long userId;
    private Long storeId;
    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> paymentIds = new ArrayList<>();
    private final List<String> pgOrderIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userId = userRepository.save(UserEntity.builder()
                .loginId("hook-" + suffix)
                .phone("993" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .passwordHash("test")
                .name("웹훅테스트")
                .build()).getId();
        storeId = storeRepository.save(StoreEntity.builder()
                .storeName("웹훅 테스트 가게")
                .address("웹훅 테스트 주소")
                .lat(new BigDecimal("37.3418421"))
                .lng(new BigDecimal("126.6866293"))
                .build()).getId();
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
    @DisplayName("1. 토스에서 직접 취소된 결제는 웹훅으로 반영되고, 같은 웹훅이 다시 와도 한 번만 반영된다")
    void syncExternalCancel() {
        Long paymentId = create(OrderStatus.DELIVERED, "DONE", AMOUNT);
        String pg = pgOf(paymentId);
        when(tossPaymentsClient.getByOrderId(pg)).thenReturn(toss(pg, "CANCELED", 0,
                List.of(new TossPaymentResponse.TossCancel("tx-console-1", AMOUNT, "2026-12-04T15:00:00+09:00"))));
        report("1. Before (웹훅 전)", paymentId);

        WebhookResult first = tossWebhookService.handle(event(pg));
        WebhookResult second = tossWebhookService.handle(event(pg));   // 토스 재전송
        report("1. After (웹훅 2번)", paymentId);

        assertThat(first).isEqualTo(WebhookResult.SYNCED);
        assertThat(second).isEqualTo(WebhookResult.MATCHED);
        assertThat(statusOf(paymentId)).isEqualTo("CANCELED");
        assertThat(balanceOf(paymentId)).isZero();
        assertThat(doneCancels(paymentId)).isEqualTo(1);   // 두 번 와도 환불 기록 1건
        assertThat(mismatch(paymentId)).isNull();          // 토스와 같아짐
    }

    @Test
    @DisplayName("2. 토스에 기록이 없는 결제의 웹훅은 위조로 보고 무시한다")
    void ignoreForgedWebhook() {
        Long paymentId = create(OrderStatus.DELIVERED, "DONE", AMOUNT);
        String pg = pgOf(paymentId);
        when(tossPaymentsClient.getByOrderId(pg))
                .thenThrow(new TossPaymentException(404, "NOT_FOUND_PAYMENT", "결제 없음", "{}"));

        WebhookResult result = tossWebhookService.handle(new TossWebhookEvent(CHANGED, "2026-12-04T15:00:00+09:00",
                new TossWebhookEvent.Data(pg, "CANCELED")));   // 본문은 "취소됨"이라고 거짓말
        System.out.printf("[2. 위조 웹훅] 결과=%s, 결제=%s·잔액 %d, 환불 기록 %d건%n",
                result, statusOf(paymentId), balanceOf(paymentId), doneCancels(paymentId));

        assertThat(result).isEqualTo(WebhookResult.IGNORED);
        assertThat(statusOf(paymentId)).isEqualTo("DONE");   // 본문을 믿었으면 CANCELED가 됐을 것
        assertThat(balanceOf(paymentId)).isEqualTo(AMOUNT);
        assertThat(doneCancels(paymentId)).isZero();
    }

    @Test
    @DisplayName("3. 우리 환불이 진행 중일 때 온 웹훅은 건너뛴다 (오판 방지)")
    void skipWhileOurRefundInProgress() {
        Long paymentId = create(OrderStatus.CANCELED, "DONE", 0);   // 잔액은 이미 차감
        jdbcTemplate.update("INSERT INTO payment_cancel (payment_id, cancel_amount, cancel_reason, status, idempotency_key) "
                + "VALUES (?, ?, '고객 취소: 테스트', 'REQUESTED', ?)", paymentId, AMOUNT, "hook-req-" + UUID.randomUUID());
        when(tossPaymentsClient.getByOrderId(pgOf(paymentId))).thenReturn(toss(pgOf(paymentId), "CANCELED", 0, List.of()));

        WebhookResult result = tossWebhookService.handle(event(pgOf(paymentId)));
        System.out.printf("[3. 우리 환불 진행 중] 결과=%s, 불일치 기록 %d건%n", result, reconRows(paymentId));

        assertThat(result).isEqualTo(WebhookResult.IN_PROGRESS);
        assertThat(reconRows(paymentId)).isZero();   // 우리 환불을 "불일치"로 착각하지 않음
    }

    @Test
    @DisplayName("4. 자동으로 못 고치는 차이(우리는 만료, 토스는 결제됨)는 대사 기록으로 남긴다")
    void recordMismatch() {
        Long paymentId = create(OrderStatus.PAYMENT_EXPIRED, "EXPIRED", AMOUNT);
        when(tossPaymentsClient.getByOrderId(pgOf(paymentId))).thenReturn(toss(pgOf(paymentId), "DONE", AMOUNT, List.of()));

        WebhookResult result = tossWebhookService.handle(event(pgOf(paymentId)));
        System.out.printf("[4. 자동 처리 불가] 결과=%s, TOSS_MISMATCH 기록 %d건%n", result, reconRows(paymentId));

        assertThat(result).isEqualTo(WebhookResult.MISMATCH_RECORDED);
        assertThat(reconRows(paymentId)).isEqualTo(1);
        assertThat(statusOf(paymentId)).isEqualTo("EXPIRED");   // 자동으로 고치지 않음
    }

    @Test
    @DisplayName("5. 관심 없는 이벤트나 우리에게 없는 결제는 무시한다")
    void ignoreOthers() {
        WebhookResult otherEvent = tossWebhookService.handle(new TossWebhookEvent("DEPOSIT_CALLBACK", null,
                new TossWebhookEvent.Data("DDIP-ANY", null)));
        WebhookResult unknown = tossWebhookService.handle(event("DDIP-NOT-OURS-" + UUID.randomUUID()));
        System.out.printf("[5. 무시] 다른 이벤트=%s, 없는 결제=%s%n", otherEvent, unknown);

        assertThat(otherEvent).isEqualTo(WebhookResult.IGNORED);
        assertThat(unknown).isEqualTo(WebhookResult.IGNORED);
    }

    // ---------- 도우미 ----------

    private Long create(OrderStatus orderStatus, String paymentStatus, int balance) {
        OrderEntity order = OrderEntity.builder()
                .orderKey("hook-" + UUID.randomUUID())
                .user(userRepository.getReferenceById(userId))
                .store(storeRepository.getReferenceById(storeId))
                .menuAmount(AMOUNT)
                .deliveryFee(0)
                .deliveryAddress("웹훅 테스트 주소")
                .deliveryLat(new BigDecimal("37.3418421"))
                .deliveryLng(new BigDecimal("126.6866293"))
                .paymentMethod("CARD")
                .build();
        order.setStatus(orderStatus);
        Long orderId = orderRepository.save(order).getId();
        String pg = "DDIP-HOOK-" + UUID.randomUUID().toString().substring(0, 12);
        Long paymentId = paymentRepository.save(PaymentEntity.builder()
                .order(orderRepository.getReferenceById(orderId))
                .pgOrderId(pg)
                .amount(AMOUNT)
                .idempotencyKey(UUID.randomUUID().toString())
                .build()).getId();
        jdbcTemplate.update("UPDATE payment SET status = ?, balance_amount = ?, payment_key = ? WHERE payment_id = ?",
                paymentStatus, balance, "key-" + pg, paymentId);
        orderIds.add(orderId);
        paymentIds.add(paymentId);
        pgOrderIds.add(pg);
        return paymentId;
    }

    private String pgOf(Long paymentId) {
        return pgOrderIds.get(paymentIds.indexOf(paymentId));
    }

    private TossWebhookEvent event(String pg) {
        return new TossWebhookEvent(CHANGED, "2026-12-04T15:00:00+09:00", new TossWebhookEvent.Data(pg, null));
    }

    private TossConfirmResult toss(String pg, String status, int balance, List<TossPaymentResponse.TossCancel> cancels) {
        return new TossConfirmResult(new TossPaymentResponse("key-" + pg, pg, status, AMOUNT, balance,
                "카드", "KRW", "2026-12-04T14:00:00+09:00", cancels), "{\"fake\":\"" + status + "\"}");
    }

    // 지금 우리 DB가 토스와 다른지 (토스 대사와 같은 기준)
    private String mismatch(Long paymentId) {
        TossCheckTarget target = new TossCheckTarget(paymentId, orderIds.get(paymentIds.indexOf(paymentId)),
                pgOf(paymentId), statusOf(paymentId), balanceOf(paymentId));
        return tossReconciler.compare(target, tossPaymentsClient.getByOrderId(pgOf(paymentId)).payment());
    }

    private void report(String title, Long paymentId) {
        String m = mismatch(paymentId);
        System.out.printf("[%s] 결제=%s·잔액 %d, 환불 기록 %d건 → 토스와 불일치 %d건%n",
                title, statusOf(paymentId), balanceOf(paymentId), doneCancels(paymentId), m == null ? 0 : 1);
    }

    private String statusOf(Long paymentId) {
        return jdbcTemplate.queryForObject("SELECT status FROM payment WHERE payment_id = ?", String.class, paymentId);
    }

    private int balanceOf(Long paymentId) {
        return jdbcTemplate.queryForObject("SELECT balance_amount FROM payment WHERE payment_id = ?", Integer.class, paymentId);
    }

    private int doneCancels(Long paymentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_cancel WHERE payment_id = ? AND status = 'DONE'", Integer.class, paymentId);
    }

    private int reconRows(Long paymentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_reconciliation WHERE payment_id = ? AND type = 'TOSS_MISMATCH'", Integer.class, paymentId);
    }
}