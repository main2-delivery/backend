package com.main2.delivery.store.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// [목적] 요청과 따로 도는 작업용 스레드. 실사 후 보정 계산(CorrectionTrigger), 재고가 줄 때 자동 발주 확인(AutoOrderTrigger)
//  계산은 가볍고(재료당 1ms 미만 + 통신) 몰려도 잠깐이라 작은 풀 + 대기열. 대기열이 넘치면 그 계산은 버림 (다음 실사 때 다시)
@Configuration
@EnableAsync
@EnableScheduling   // 자동 발주 하루 한 번 훑기 (AutoOrderScheduler)
public class AsyncConfig {

    @Bean(name = "correctionExecutor")
    public Executor correctionExecutor(){
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("correction-");
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
        executor.initialize();
        return executor;
    }

    // 자동 발주 확인: 재료가 안전재고 밑으로 떨어진 순간에만 신호가 옴. ml-python 을 기다리는 동안 DB 잠금·커넥션은 안 쥠
    //  대기열이 넘치면 버림 (하루 한 번 훑기가 다시 잡음)
    @Bean(name = "autoOrderExecutor")
    public Executor autoOrderExecutor(){
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("auto-order-");
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
        executor.initialize();
        return executor;
    }
}
