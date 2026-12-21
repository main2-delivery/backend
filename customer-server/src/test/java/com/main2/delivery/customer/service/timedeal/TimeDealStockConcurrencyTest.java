package com.main2.delivery.customer.service.timedeal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.main2.delivery.customer.repository.timedeal.TimeDealStockRedisRepository;

// 타임딜 선착순 차감 동시성 (DUDU-113). 진짜 Redis(도커)로 돌림, CI 제외
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class TimeDealStockConcurrencyTest {

    static final long DEAL_ID = 999_113L;    // 테스트 전용 번호
    static final int QUANTITY = 300;
    static final int REQUESTS = 1000;
    static final int USERS = 500;            // 500명이 2번씩
    static final int THREADS = 100;

    @Autowired TimeDealStockRedisRepository stockRepository;

    @AfterEach
    void tearDown() {
        stockRepository.clear(DEAL_ID);
    }

    @Test
    @DisplayName("1,000건 동시 요청 → 정확히 300개, 1인 1개")
    void claimConcurrently() throws InterruptedException {
        stockRepository.reset(DEAL_ID, QUANTITY);
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(REQUESTS);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger soldOut = new AtomicInteger();
        AtomicInteger already = new AtomicInteger();

        for (int i = 0; i < REQUESTS; i++) {
            long userId = 1 + (i % USERS);
            long orderId = 10_000 + i;           // 요청마다 다른 주문
            executor.submit(() -> {
                try {
                    start.await();
                    long result = stockRepository.tryClaim(DEAL_ID, userId, orderId);
                    if (result == TimeDealStockRedisRepository.SUCCESS) success.incrementAndGet();
                    else if (result == TimeDealStockRedisRepository.SOLD_OUT) soldOut.incrementAndGet();
                    else if (result == TimeDealStockRedisRepository.ALREADY_BOUGHT) already.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        long t0 = System.nanoTime();
        start.countDown();
        boolean finished = done.await(60, TimeUnit.SECONDS);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000;
        executor.shutdown();

        System.out.printf("[113] 성공 %d / 마감 %d / 중복 %d / %dms%n",
                success.get(), soldOut.get(), already.get(), elapsedMs);
        assertThat(finished).isTrue();
        assertThat(success.get()).isEqualTo(QUANTITY);
        assertThat(stockRepository.remaining(DEAL_ID)).isZero();
        assertThat(stockRepository.buyerCount(DEAL_ID)).isEqualTo(QUANTITY);
    }

    @Test
    @DisplayName("승인 실패 되돌림: 같은 주문만 한 번 복구, 재시도는 통과")
    void rollbackAndRetry() {
        stockRepository.reset(DEAL_ID, 1);

        assertThat(stockRepository.tryClaim(DEAL_ID, 1L, 100L)).isEqualTo(TimeDealStockRedisRepository.SUCCESS);
        // 같은 주문 재시도 → 내 몫
        assertThat(stockRepository.tryClaim(DEAL_ID, 1L, 100L)).isEqualTo(TimeDealStockRedisRepository.ALREADY_MINE);
        // 같은 사람 다른 주문 → 1인 1개
        assertThat(stockRepository.tryClaim(DEAL_ID, 1L, 101L)).isEqualTo(TimeDealStockRedisRepository.ALREADY_BOUGHT);
        // 다른 사람 → 마감
        assertThat(stockRepository.tryClaim(DEAL_ID, 2L, 200L)).isEqualTo(TimeDealStockRedisRepository.SOLD_OUT);

        // 다른 주문 번호로 되돌리기 → 무시
        stockRepository.rollback(DEAL_ID, 1L, 999L);
        assertThat(stockRepository.remaining(DEAL_ID)).isZero();
        // 맞는 주문으로 두 번 되돌려도 한 번만
        stockRepository.rollback(DEAL_ID, 1L, 100L);
        stockRepository.rollback(DEAL_ID, 1L, 100L);
        assertThat(stockRepository.remaining(DEAL_ID)).isEqualTo(1);

        // 되돌린 자리를 다른 사람이 가져감
        assertThat(stockRepository.tryClaim(DEAL_ID, 2L, 200L)).isEqualTo(TimeDealStockRedisRepository.SUCCESS);
    }
}