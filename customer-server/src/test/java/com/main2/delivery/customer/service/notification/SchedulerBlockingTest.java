package com.main2.delivery.customer.service.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

// 스케줄러 스레드가 1개일 때, 오래 걸리는 작업(대량 발송) 하나가 다른 작업(SSE 하트비트)을 얼마나 밀어내는지 측정
@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class SchedulerBlockingTest {

    @Test
    @DisplayName("1단계: 스케줄러 스레드 1개 vs 3개 — 하트비트가 밀린 최대 시간")
    void compare() throws InterruptedException {
        long gapWithOne = maxHeartbeatGap(1);
        long gapWithThree = maxHeartbeatGap(3);

        System.out.println("[스케줄러 1개] 하트비트 최대 간격: " + gapWithOne + "ms (원래 100ms마다)");
        System.out.println("[스케줄러 3개] 하트비트 최대 간격: " + gapWithThree + "ms (원래 100ms마다)");

        assertThat(gapWithThree).isLessThan(gapWithOne);
    }

    // poolSize개 스레드짜리 스케줄러에서 하트비트(100ms마다) + 오래 걸리는 작업(1초)을 같이 돌리고,
    // 하트비트 사이 간격이 가장 길었던 값을 돌려줌
    private long maxHeartbeatGap(int poolSize) throws InterruptedException {
        // ThreadPoolTaskScheduler = 스프링 @Scheduled가 실제로 쓰는 스케줄러
        // application.yml의 spring.task.scheduling.pool.size가 바로 이 setPoolSize 값
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(poolSize);
        scheduler.setThreadNamePrefix("sched-");
        scheduler.initialize();   // 스레드풀 준비

        // 하트비트가 찍힌 시각을 모아 둘 리스트
        // 스케줄러 스레드가 넣고, 이 테스트 스레드가 읽음 → 여러 스레드가 같이 쓰는 리스트
        // Collections.synchronizedList = 넣기·읽기를 한 번에 한 스레드만 하게 감싼 리스트 (3차에서 자세히)
        List<Long> beats = Collections.synchronizedList(new ArrayList<>());

        // 하트비트: 100ms마다 지금 시각을 기록 (SSE 하트비트 흉내)
        // () -> { ... } = 람다. "할 일" 하나를 객체처럼 넘기는 문법 (Runnable 인터페이스를 짧게 쓴 것)
        scheduler.scheduleAtFixedRate(() -> beats.add(System.nanoTime()), Duration.ofMillis(100));

        Thread.sleep(150);   // 하트비트가 몇 번 돌게 잠깐 기다림

        // 오래 걸리는 작업: 1초 동안 스레드를 붙잡고 있음 (대량 알림 발송 흉내)
        scheduler.schedule(() -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, Instant.now());

        Thread.sleep(1500);   // 오래 걸리는 작업이 끝날 때까지 지켜봄
        scheduler.shutdown(); // 스케줄러 스레드 정리

        // 연속된 하트비트 사이 간격 중 가장 긴 것 찾기
        long maxGapMs = 0;
        synchronized (beats) {   // synchronizedList를 for문으로 훑을 때는 이렇게 직접 잠가야 함
            for (int i = 1; i < beats.size(); i++) {
                long gapMs = (beats.get(i) - beats.get(i - 1)) / 1_000_000;
                maxGapMs = Math.max(maxGapMs, gapMs);
            }
        }
        return maxGapMs;
    }
}