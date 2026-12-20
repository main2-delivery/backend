package com.main2.delivery.customer.config;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// 알림 발송 전용 스레드풀(일꾼 모음)을 만들어서 스프링 보관함에 넣어 두는 설정 파일
// @Configuration = "이 클래스 안의 @Bean 메서드들이 만든 객체를 보관함에 넣어 줘"
@Configuration
public class PushExecutorConfig {

    // 서버에서 쓸 스레드풀 (서버 켤 때 한 번 만들어짐)
    // @Value(":4") = yml에 값이 없으면 4를 씀
    // destroyMethod = "shutdown" = 서버 끌 때 스프링이 shutdown()을 불러 줌
    //   → 새 일은 그만 받고, 받아 둔 일은 끝까지 하고 정리
    @Bean(destroyMethod = "shutdown")
    public ExecutorService pushExecutor(@Value("${ddip.push.threads:4}") int threads,
                                        @Value("${ddip.push.queue-size:100}") int queueSize) {
        return createPushExecutor(threads, queueSize);
    }

    // 스레드풀을 실제로 만드는 메서드
    // static = 객체 없이 PushExecutorConfig.createPushExecutor(...)로 바로 부를 수 있음
    //   → 테스트에서도 서버랑 "똑같은 모양"의 스레드풀을 만들려고 static으로 둠
    public static ExecutorService createPushExecutor(int threads, int queueSize) {

        // 스레드 이름에 붙일 번호 (1, 2, 3 ...)
        // AtomicInteger = 여러 스레드가 동시에 번호를 받아 가도 번호가 안 겹치는 숫자
        AtomicInteger number = new AtomicInteger(1);

        // ThreadFactory = 일꾼 스레드를 "어떻게 만들지" 정하는 것
        // runnable -> { ... } = 람다 (JAVA.pdf p.51)
        // 여기서는 이름만 "push-worker-1", "push-worker-2" ... 로 붙임 → 로그에서 누가 보냈는지 보임
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable);
            thread.setName("push-worker-" + number.getAndIncrement());   // 지금 번호를 쓰고 1 올림
            return thread;
        };

        // ThreadPoolExecutor = 스레드풀 본체. 괄호 안 값 7개
        return new ThreadPoolExecutor(
                threads,                                    // ① 평소 일꾼 수
                threads,                                    // ② 최대 일꾼 수 (①과 같게 = 고정 인원)
                0L, TimeUnit.MILLISECONDS,                  // ③④ 남는 일꾼을 내보낼 시간 (고정 인원이라 안 씀)
                new ArrayBlockingQueue<>(queueSize),        // ⑤ 대기 줄. 크기가 정해진 줄 (꽉 차면 더 못 섬)
                factory,                                    // ⑥ 일꾼 만드는 방법 (위에서 만든 이름 붙이기)
                new ThreadPoolExecutor.CallerRunsPolicy()   // ⑦ 줄까지 꽉 차면? → 넣으려던 스레드가 직접 실행 (버리지 않음)
        );
    }
}