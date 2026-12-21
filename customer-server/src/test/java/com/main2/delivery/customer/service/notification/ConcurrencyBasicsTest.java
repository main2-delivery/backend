package com.main2.delivery.customer.service.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

// 공부용: 여러 스레드가 같은 변수·리스트를 동시에 건드리면 진짜로 틀리는 걸 눈으로 확인
@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class ConcurrencyBasicsTest {

    private int plainCount = 0;                               // 그냥 int
    private final AtomicInteger atomicCount = new AtomicInteger(0);
    private int syncCount = 0;                                // synchronized로 지키는 int
    private final Object lock = new Object();                 // synchronized에 쓰는 자물쇠

    @Test
    @DisplayName("숫자 더하기: 스레드 10개 x 1만 번 = 정답 10만")
    void count() throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(10);   // 콜센터 예제(p.50)처럼 고정 10명
        for (int t = 0; t < 10; t++) {
            pool.submit(() -> {
                for (int i = 0; i < 10_000; i++) {
                    plainCount++;                  // ① 그냥 더하기 → 틀림
                    atomicCount.incrementAndGet(); // ② Atomic → 맞음
                    synchronized (lock) {          // ③ 한 번에 한 명만 → 맞음
                        syncCount++;
                    }
                }
            });
        }
        pool.shutdown();                              // 새 일 그만 받기
        pool.awaitTermination(10, TimeUnit.SECONDS);  // 다 끝날 때까지 최대 10초 기다림

        System.out.println("① 그냥 int      : " + plainCount + "  ← 10만보다 작게 나오면 동시에 더하다 잃어버린 것");
        System.out.println("② AtomicInteger : " + atomicCount.get());
        System.out.println("③ synchronized  : " + syncCount);
        assertThat(atomicCount.get()).isEqualTo(100_000);
        assertThat(syncCount).isEqualTo(100_000);
    }

    @Test
    @DisplayName("리스트에 넣기: 스레드 10개 x 1천 번 = 정답 1만 개")
    void list() throws InterruptedException {
        List<Integer> plainList = new ArrayList<>();
        List<Integer> syncList = Collections.synchronizedList(new ArrayList<>());

        ExecutorService pool = Executors.newFixedThreadPool(10);
        for (int t = 0; t < 10; t++) {
            pool.submit(() -> {
                for (int i = 0; i < 1_000; i++) {
                    plainList.add(i);   // 그냥 ArrayList → 개수가 모자라거나 안에서 에러가 남
                    syncList.add(i);    // synchronizedList → 정확히 1만 개
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);

        System.out.println("그냥 ArrayList      : " + plainList.size() + "개");
        System.out.println("synchronizedList   : " + syncList.size() + "개");
        assertThat(syncList).hasSize(10_000);
    }
}