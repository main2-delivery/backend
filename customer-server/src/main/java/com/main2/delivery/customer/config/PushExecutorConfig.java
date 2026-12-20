package com.main2.delivery.customer.config;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PushExecutorConfig {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService pushExecutor(@Value("${ddip.push.threads:4}") int threads,
                                        @Value("${ddip.push.queue-size:100}") int queueSize) {
        return createPushExecutor(threads, queueSize);
    }

    // 동시에 Firebase로 나갈 수 있는 요청 수를 제한하는 "열쇠 묶음"
    // Semaphore(4) = 열쇠 4개. 열쇠를 받은 스레드만 보낼 수 있고, 다 쓰면 반납
    // 열쇠가 없으면 누가 반납할 때까지 기다림
    @Bean
    public Semaphore pushPermits(@Value("${ddip.push.max-concurrent:4}") int maxConcurrent) {
        return new Semaphore(maxConcurrent);
    }

    public static ExecutorService createPushExecutor(int threads, int queueSize) {
        AtomicInteger number = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable);
            thread.setName("push-worker-" + number.getAndIncrement());
            return thread;
        };
        return new ThreadPoolExecutor(
                threads,
                threads,
                0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueSize),
                factory,
                new ThreadPoolExecutor.CallerRunsPolicy()
        );
    }
}