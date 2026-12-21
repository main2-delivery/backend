package com.main2.delivery.customer.service.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.customer.config.PushExecutorConfig;

@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class PushBenchmarkTest {

    private static final int USERS = 10_000;
    private static final long DELAY_MS = 100;
    private static final int ROUNDS = 3;
    private static final PushMessage MESSAGE = new PushMessage(NotificationType.TIMEDEAL, 1L, "측정", "측정");

    @Test
    @DisplayName("2단계: 일꾼 스레드 수별 발송 시간")
    void byThreadCount() {
        List<String> tokens = makeTokens();
        int[] threadCounts = {1, 2, 4, 8, 16, 32};
        for (int threads : threadCounts) {
            ExecutorService executor = PushExecutorConfig.createPushExecutor(threads, 100);
            // 열쇠를 넉넉히(100개) → 이 테스트에서는 동시 발송 제한이 없는 것과 같음
            PushDispatcher dispatcher = new PushDispatcher(new FakePushSender(DELAY_MS), executor, new Semaphore(100));

            long total = 0;
            for (int round = 0; round < ROUNDS; round++) {
                long start = System.nanoTime();
                PushResult result = dispatcher.dispatch(MESSAGE, tokens);
                total += (System.nanoTime() - start) / 1_000_000;
                assertThat(result.success()).isEqualTo(USERS);
            }
            System.out.println("[스레드 " + threads + "개] 평균 " + (total / ROUNDS) + "ms");
            executor.shutdown();
        }
    }

    @Test
    @DisplayName("3단계: 대기 줄이 꽉 차면 넣으려던 스레드가 직접 보냄")
    void callerRunsWhenQueueIsFull() {
        ExecutorService executor = PushExecutorConfig.createPushExecutor(2, 2);
        FakePushSender fake = new FakePushSender(DELAY_MS);
        PushDispatcher dispatcher = new PushDispatcher(fake, executor, new Semaphore(100));

        PushResult result = dispatcher.dispatch(MESSAGE, makeTokens());
        executor.shutdown();

        TreeSet<String> names;
        synchronized (fake.getThreadNames()) {
            names = new TreeSet<>(fake.getThreadNames());
        }
        System.out.println("[대기 줄 2칸] 성공 " + result.success() + ", 보낸 스레드들: " + names);
        assertThat(result.success()).isEqualTo(USERS);
    }

    @Test
    @DisplayName("4단계: 열쇠(Semaphore)로 동시에 Firebase로 나가는 수를 제한")
    void semaphoreLimitsConcurrency() {
        // 일꾼 4명 + 대기 줄 2칸 → 줄이 차면 넣으려던 스레드까지 동시에 보내서 4개를 넘을 수 있음
        int withoutLimit = maxRunning(new Semaphore(100));   // 열쇠 사실상 무제한
        int withLimit = maxRunning(new Semaphore(2));        // 열쇠 2개

        System.out.println("[열쇠 무제한] 동시에 보낸 최대 수: " + withoutLimit);
        System.out.println("[열쇠 2개]   동시에 보낸 최대 수: " + withLimit);
        assertThat(withLimit).isLessThanOrEqualTo(2);
    }

    @Test
    @DisplayName("4단계: 잠깐 실패한 묶음은 한 번 더 보내서 살림")
    void retryFailedChunks() {
        ExecutorService executor = PushExecutorConfig.createPushExecutor(4, 100);
        FakePushSender fake = new FakePushSender(DELAY_MS, 3);   // 처음 3묶음(1,500대)은 잠깐 실패
        PushDispatcher dispatcher = new PushDispatcher(fake, executor, new Semaphore(100));

        PushResult result = dispatcher.dispatch(MESSAGE, makeTokens());
        executor.shutdown();

        System.out.println("[재시도] 성공 " + result.success() + ", 실패 " + result.failure()
                + ", 두 번째에도 실패 " + result.retryTokens().size());
        assertThat(result.success()).isEqualTo(USERS);
        assertThat(result.retryTokens()).isEmpty();
    }

    private int maxRunning(Semaphore permits) {
        ExecutorService executor = PushExecutorConfig.createPushExecutor(4, 2);
        FakePushSender fake = new FakePushSender(DELAY_MS);
        new PushDispatcher(fake, executor, permits).dispatch(MESSAGE, makeTokens());
        executor.shutdown();
        return fake.getMaxRunning();
    }

    private List<String> makeTokens() {
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < USERS; i++) {
            tokens.add("fake-token-" + i);
        }
        return tokens;
    }
}