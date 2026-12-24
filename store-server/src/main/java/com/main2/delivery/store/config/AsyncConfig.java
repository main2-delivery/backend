package com.main2.delivery.store.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// [목적] 요청과 따로 도는 작업용 스레드. 실사 후 보정 계산(CorrectionTrigger), 재고가 줄 때 자동 발주 확인(AutoOrderTrigger)
//  계산은 가볍고(재료당 1ms 미만 + 통신) 몰려도 잠깐이라 작은 풀 + 대기열. 대기열이 넘치면 그 계산은 버림 (다음 실사 때 다시)
@Configuration
@EnableAsync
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

    // 자동 발주 확인: 주문마다 신호가 오지만 대부분은 "안전재고 위" 확인(쿼리 1번)으로 끝남. 계산은 가게마다 잠가서 하나씩
    //  대기열이 넘치면 버림 (다음 차감 때 다시 확인)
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
