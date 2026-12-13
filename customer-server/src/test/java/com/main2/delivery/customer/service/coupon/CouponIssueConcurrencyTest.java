package com.main2.delivery.customer.service.coupon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.core.entity.UserCouponEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.coupon.CouponEventCreateRequest;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.UserCouponRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

// 선착순 쿠폰 동시성 Before(DB 비관적 락) / After(Redis Lua) 비교 (DUDU-41)
// 진짜 DB·Redis(도커)로 돌림. CI에는 MySQL이 없어서 건너뜀 (로컬에서만 실행)
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class CouponIssueConcurrencyTest {

    static final int COUPONS = 100;        // 쿠폰 수량
    static final int REQUESTS = 1000;      // 동시 요청 수
    static final int USERS = 200;          // 유저 200명이 5번씩 연타
    static final int THREADS = 100;        // 동시에 요청을 쏘는 스레드
    static final int ROUNDS = 3;           // 1라운드는 워밍업 성격

    @Autowired CouponIssueService couponIssueService;
    @Autowired CouponEventService couponEventService;
    @Autowired CouponEventRepository couponEventRepository;
    @Autowired UserCouponRepository userCouponRepository;
    @Autowired UserRepository userRepository;
    @Autowired TransactionTemplate transactionTemplate;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired StringRedisTemplate redis;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> eventIds = new ArrayList<>();

    // 테스트용 유저 200명 (로그인 ID·전화번호는 UNIQUE라 매번 다른 값)
    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        int phoneBase = (int) (Math.random() * 9_000_000);
        List<UserEntity> users = new ArrayList<>();
        for (int i = 0; i < USERS; i++) {
            users.add(UserEntity.builder()
                    .loginId("cp-" + suffix + "-" + i)
                    .phone("998" + String.format("%08d", phoneBase + i))
                    .passwordHash("test")
                    .name("쿠폰테스트")
                    .build());
        }
        userRepository.saveAll(users).forEach(u -> userIds.add(u.getId()));
    }

    // 만든 순서의 반대로 지움 (쿠폰 → 이벤트 → 유저, 외래키 때문) + Redis 키
    @AfterEach
    void tearDown() {
        for (Long eventId : eventIds) {
            jdbcTemplate.update("DELETE FROM user_coupon WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM coupon_event WHERE event_id = ?", eventId);
            redis.delete(List.of("coupon:" + eventId + ":stock", "coupon:" + eventId + ":issued"));
        }
        userRepository.deleteAllByIdInBatch(userIds);
    }

    @Test
    @DisplayName("쿠폰 100장에 1,000건 동시 요청: DB 락과 Redis Lua 모두 정확히 100장, 중복 0")
    void compareDbLockAndRedisLua() throws InterruptedException {
        List<Result> before = new ArrayList<>();
        List<Result> after = new ArrayList<>();

        for (int round = 1; round <= ROUNDS; round++) {
            before.add(runRound("Before DB락  R" + round, this::issueWithDbLock));
            after.add(runRound("After  Lua   R" + round, couponIssueService::issue));
        }

        System.out.println("\n========== 선착순 쿠폰 " + COUPONS + "장 / 동시 " + REQUESTS + "건 ==========");
        before.forEach(r -> System.out.println(r.line()));
        after.forEach(r -> System.out.println(r.line()));
        System.out.printf("평균(2~%d라운드) Before %.0f ms (%.0f req/s) / After %.0f ms (%.0f req/s)%n",
                ROUNDS, avgMs(before), REQUESTS * 1000.0 / avgMs(before),
                avgMs(after), REQUESTS * 1000.0 / avgMs(after));
    }

    // ===== Before: DB 비관적 락 (SELECT ... FOR UPDATE 로 이벤트 행을 잠그고 한 줄로 처리) =====
    private void issueWithDbLock(Long userId, Long eventId) {
        transactionTemplate.executeWithoutResult(status -> {
            CouponEventEntity event = entityManager.find(
                    CouponEventEntity.class, eventId, LockModeType.PESSIMISTIC_WRITE);
            if (event.getIssuedCount() >= event.getTotalQuantity()) {
                throw new BusinessException(CouponErrorCode.COUPON_SOLD_OUT);
            }
            if (userCouponRepository.existsByEventIdAndUserId(eventId, userId)) {
                throw new BusinessException(CouponErrorCode.COUPON_ALREADY_ISSUED);
            }
            couponEventRepository.increaseIssued(eventId);
            userCouponRepository.save(UserCouponEntity.issue(
                    event, userRepository.getReferenceById(userId), LocalDateTime.now()));
        });
    }

    // ===== 한 라운드: 새 이벤트 만들고 → 1,000건 동시 출발 → 결과 검증 =====
    private Result runRound(String label, BiConsumer<Long, Long> issue) throws InterruptedException {
        Long eventId = createEvent();
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(REQUESTS);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(REQUESTS);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger soldOut = new AtomicInteger();
        AtomicInteger already = new AtomicInteger();
        AtomicInteger error = new AtomicInteger();

        for (int i = 0; i < REQUESTS; i++) {
            Long userId = userIds.get(i % USERS);
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    issue.accept(userId, eventId);
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    if (e.getErrorCode() == CouponErrorCode.COUPON_SOLD_OUT) soldOut.incrementAndGet();
                    else if (e.getErrorCode() == CouponErrorCode.COUPON_ALREADY_ISSUED) already.incrementAndGet();
                    else error.incrementAndGet();
                } catch (Exception e) {
                    error.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        // 스레드가 100개라 1,000개가 다 ready 될 수는 없음 → 출발 신호 먼저, 시간은 출발~전부 완료
        long t0 = System.nanoTime();
        start.countDown();
        boolean finished = done.await(120, TimeUnit.SECONDS);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000;
        executor.shutdown();

        // 검증: 정확히 100장, 한 사람 1장, DB 카운터도 100
        long dbIssued = userCouponRepository.countByEventId(eventId);
        long distinctUsers = userCouponRepository.findUserIdsByEventId(eventId).stream().distinct().count();
        int issuedCount = couponEventRepository.findById(eventId).orElseThrow().getIssuedCount();

        assertThat(finished).as(label + " 120초 안에 끝남").isTrue();
        assertThat(error.get()).as(label + " 예상 못 한 에러").isZero();
        assertThat(success.get()).as(label + " 성공 수").isEqualTo(COUPONS);
        assertThat(dbIssued).as(label + " DB 발급 수").isEqualTo(COUPONS);
        assertThat(distinctUsers).as(label + " 중복 없는 유저 수").isEqualTo(COUPONS);
        assertThat(issuedCount).as(label + " issued_count").isEqualTo(COUPONS);

        return new Result(label, success.get(), soldOut.get(), already.get(), dbIssued, distinctUsers, elapsedMs);
    }

    private Long createEvent() {
        CouponEventCreateRequest req = new CouponEventCreateRequest();
        req.setName("동시성 테스트 쿠폰");
        req.setDiscountAmount(3000);
        req.setMinOrderAmount(15000);
        req.setTotalQuantity(COUPONS);
        req.setValidDays(7);
        req.setStartsAt(LocalDateTime.now().minusHours(1));
        req.setEndsAt(LocalDateTime.now().plusHours(1));
        Long eventId = couponEventService.create(req);   // DB 저장 + Redis 재고 세팅
        eventIds.add(eventId);
        return eventId;
    }

    private double avgMs(List<Result> results) {
        return results.stream().skip(1).mapToLong(Result::elapsedMs).average().orElse(0);
    }

    record Result(String label, int success, int soldOut, int already,
                  long dbIssued, long distinctUsers, long elapsedMs) {
        String line() {
            return String.format("%s | 성공 %d, 소진 %d, 이미받음 %d | DB %d장, 유저 %d명 | %d ms (%.0f req/s)",
                    label, success, soldOut, already, dbIssued, distinctUsers,
                    elapsedMs, REQUESTS * 1000.0 / Math.max(1, elapsedMs));
        }
    }
}