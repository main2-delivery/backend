package com.main2.delivery.store.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// [목적] 요청과 따로 도는 작업용 스레드. 지금은 실사 후 보정 계산(CorrectionTrigger)만 씀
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
}
