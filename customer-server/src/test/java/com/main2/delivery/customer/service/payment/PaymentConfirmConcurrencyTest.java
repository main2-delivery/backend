package com.main2.delivery.customer.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.client.toss.TossPaymentsClient;
import com.main2.delivery.customer.dto.payment.PaymentConfirmRequest;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// 진짜 DB(도커 MySQL·Redis)로 돌리는 통합 테스트. 토스는 가짜로 바꿔 호출 횟수를 셈
// GitHub CI에는 MySQL이 없어서 CI에서는 건너뜀 (로컬에서만 실행)
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class PaymentConfirmConcurrencyTest {

    @Autowired PaymentService paymentService;
    @Autowired PaymentRepository paymentRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;

    // 토스 대신 가짜: 호출 횟수를 세고, 실제 PG처럼 0.3초 늦게 승인 응답
    @MockitoBean TossPaymentsClient tossPaymentsClient;
    private final AtomicInteger tossCalls = new AtomicInteger();

    private static final int AMOUNT = 22000;
    private Long userId;
    private Long storeId;
    private Long orderId;
    private Long paymentId;
    private String pgOrderId;

    // 테스트마다 고객·가게·결제대기 주문·결제(READY)를 새로 만듦
    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userId = userRepository.save(UserEntity.builder()
                .loginId("pay-test-" + suffix)
                .phone("998" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .passwordHash("test")
                .name("결제동시성")
                .build()).getId();
        storeId = storeRepository.save(StoreEntity.builder()
                .storeName("결제 동시성 테스트 가게")
                .address("결제 동시성 테스트 주소")
                .lat(new BigDecimal("37.3418421"))
                .lng(new BigDecimal("126.6866293"))
                .build()).getId();

        OrderEntity order = OrderEntity.builder()
                .orderKey("pay-test-" + UUID.randomUUID())
                .user(userRepository.getReferenceById(userId))
                .store(storeRepository.getReferenceById(storeId))
                .menuAmount(AMOUNT)
                .deliveryFee(0)
                .deliveryAddress("결제 동시성 테스트 주소")
                .deliveryLat(new BigDecimal("37.3418421"))
                .deliveryLng(new BigDecimal("126.6866293"))
                .paymentMethod("CARD")
                .build();
        order.setStatus(OrderStatus.PAYMENT_PENDING);
        orderId = orderRepository.save(order).getId();

        pgOrderId = "DDIP-TEST-" + suffix;
        paymentId = paymentRepository.save(PaymentEntity.builder()
                .order(orderRepository.getReferenceById(orderId))
                .pgOrderId(pgOrderId)
                .amount(AMOUNT)
                .idempotencyKey(UUID.randomUUID().toString())
                .build()).getId();

        tossCalls.set(0);
        when(tossPaymentsClient.confirm(anyString(), anyString(), anyInt(), anyString())).thenAnswer(inv -> {
            tossCalls.incrementAndGet();
            Thread.sleep(300);   // PG 응답 지연 → 이 사이에 다른 요청들이 겹침
            String paymentKey = inv.getArgument(0);
            String orderId = inv.getArgument(1);
            int amount = inv.getArgument(2);
            TossPaymentResponse body = new TossPaymentResponse(paymentKey, orderId, "DONE", amount, amount,
                    "카드", "KRW", "2026-12-02T16:00:00+09:00", List.of());
            return new TossConfirmResult(body, "{\"fake\":true}");
        });
    }

    // 만든 순서의 반대로 지움 (결제 → 주문 → 가게 → 고객, 외래키 때문)
    @AfterEach
    void tearDown() {
        if (paymentId != null) paymentRepository.deleteById(paymentId);
        if (orderId != null) orderRepository.deleteById(orderId);
        if (storeId != null) storeRepository.deleteById(storeId);
        if (userId != null) userRepository.deleteById(userId);
    }

    @Test
    @DisplayName("같은 결제에 승인 요청이 동시에 10개 와도 토스 승인 호출은 1번")
    void confirmAtSameTime() throws InterruptedException {
        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();   // 출발 신호까지 대기 → 10개가 동시에 출발
                    PaymentConfirmRequest req = new PaymentConfirmRequest();
                    req.setPaymentKey("test-payment-key");
                    req.setOrderId(pgOrderId);
                    req.setAmount(AMOUNT);
                    paymentService.confirm(userId, req);
                    success.incrementAndGet();
                } catch (Exception e) {
                    fail.incrementAndGet();   // 409 (승인 진행 중·이미 결제됨) 등
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await();
        start.countDown();   // 출발!
        done.await(15, TimeUnit.SECONDS);
        executor.shutdown();

        PaymentEntity payment = paymentRepository.findById(paymentId).orElseThrow();
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        System.out.printf("토스 승인 호출=%d, 성공=%d, 실패=%d, 결제 상태=%s, 주문 상태=%s%n",
                tossCalls.get(), success.get(), fail.get(), payment.getStatus(), order.getStatus());

        // [1] PG에는 딱 한 번만 승인 요청
        assertThat(tossCalls.get()).isEqualTo(1);
        // [2] 성공은 1건, 나머지는 실패
        assertThat(success.get()).isEqualTo(1);
        assertThat(fail.get()).isEqualTo(threadCount - 1);
        // [3] 최종 상태가 맞음
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.DONE);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
    }
}