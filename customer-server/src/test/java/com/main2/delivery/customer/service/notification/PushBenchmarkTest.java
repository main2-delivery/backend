package com.main2.delivery.customer.service.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.customer.config.PushExecutorConfig;

@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class PushBenchmarkTest {

    private static final int USERS = 10_000;   // 기기 1만 대 = 묶음 20개
    private static final long DELAY_MS = 100;  // 묶음 하나당 걸리는 척할 시간
    private static final int ROUNDS = 3;

    @Test
    @DisplayName("2단계: 일꾼 스레드 수별 발송 시간 (1개 = 1차 순서대로와 같음)")
    void byThreadCount() {
        List<String> tokens = makeTokens();
        PushMessage message = new PushMessage(NotificationType.TIMEDEAL, 1L, "측정", "측정");

        int[] threadCounts = {1, 2, 4, 8, 16, 32};
        for (int threads : threadCounts) {
            // 서버랑 똑같은 모양의 스레드풀 (대기 줄은 넉넉하게 100)
            ExecutorService executor = PushExecutorConfig.createPushExecutor(threads, 100);
            PushDispatcher dispatcher = new PushDispatcher(new FakePushSender(DELAY_MS), executor);

            long total = 0;
            for (int round = 0; round < ROUNDS; round++) {
                long start = System.nanoTime();
                PushResult result = dispatcher.dispatch(message, tokens);
                total += (System.nanoTime() - start) / 1_000_000;
                assertThat(result.success()).isEqualTo(USERS);
            }
            System.out.println("[스레드 " + threads + "개] 평균 " + (total / ROUNDS) + "ms");

            executor.shutdown();   // 다 쓴 스레드풀 정리 (안 하면 일꾼 스레드가 계속 남아 있음)
        }
    }

    @Test
    @DisplayName("3단계: 대기 줄이 꽉 차면 넣으려던 스레드가 직접 보냄 (CallerRunsPolicy)")
    void callerRunsWhenQueueIsFull() {
        List<String> tokens = makeTokens();
        PushMessage message = new PushMessage(NotificationType.TIMEDEAL, 1L, "측정", "측정");

        // 일꾼 2명 + 대기 줄 2칸 → 묶음 20개를 한꺼번에 넣으면 금방 꽉 참
        ExecutorService executor = PushExecutorConfig.createPushExecutor(2, 2);
        FakePushSender fake = new FakePushSender(DELAY_MS);
        PushDispatcher dispatcher = new PushDispatcher(fake, executor);

        PushResult result = dispatcher.dispatch(message, tokens);
        executor.shutdown();

        // 누가 보냈는지 이름 모으기 (TreeSet = 중복 없이 이름순 정렬)
        TreeSet<String> names;
        synchronized (fake.getThreadNames()) {   // synchronizedList를 통째로 읽을 때는 직접 잠가야 함
            names = new TreeSet<>(fake.getThreadNames());
        }
        System.out.println("[대기 줄 2칸] 성공 " + result.success() + ", 보낸 스레드들: " + names);

        assertThat(result.success()).isEqualTo(USERS);   // 줄이 꽉 차도 하나도 안 버림
        assertThat(names).contains("push-worker-1", "push-worker-2");
    }

    private List<String> makeTokens() {
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < USERS; i++) {
            tokens.add("fake-token-" + i);
        }
        return tokens;
    }
}