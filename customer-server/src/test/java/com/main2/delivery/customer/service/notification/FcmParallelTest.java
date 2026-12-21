package com.main2.delivery.customer.service.notification;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.main2.delivery.customer.config.PushExecutorConfig;

// 진짜 서버에서 일꾼 4명이 1명보다 10%밖에 안 빨랐던 원인 가리기
// 원인 후보 1: 실패할 때마다 라이브러리가 콘솔(System.err)에 에러를 찍는데, 콘솔은 한 번에 한 스레드만 씀 → 줄 섬
// 원인 후보 2: 라이브러리가 묶음 안 500개를 이미 동시에 보내서, 우리가 더 동시에 넣어도 라이브러리 한계에 걸림
// 방법: 에러 출력을 켠 채로 / 버린 채로, 순서대로 vs 일꾼 4명을 각각 잼 (dry run이라 실제로는 안 보냄)
@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class FcmParallelTest {

    private static final int USERS = 10_000;   // 묶음 20개
    private static final int CHUNK = 500;

    @Test
    @DisplayName("원인 가리기: 에러 출력 켬/끔 x 순서대로/일꾼 4명")
    void findCause() throws Exception {
        FirebaseMessaging messaging = connect();
        List<MulticastMessage> chunks = makeChunks();

        messaging.sendEachForMulticast(chunks.get(0), true);   // 워밍업 (연결 준비, 안 잼)

        PrintStream originalErr = System.err;                   // 원래 에러 출력 자리 기억해 두기

        long seqOn = sequential(messaging, chunks);
        long parOn = parallel(messaging, chunks);

        // System.setErr = 에러 출력 자리를 바꿈
        // OutputStream.nullOutputStream() = 아무것도 안 쓰고 버리는 출력 자리 (Java 11+)
        System.setErr(new PrintStream(OutputStream.nullOutputStream()));
        long seqOff;
        long parOff;
        try {
            seqOff = sequential(messaging, chunks);
            parOff = parallel(messaging, chunks);
        } finally {
            System.setErr(originalErr);                         // 무조건 원래대로 돌려놓기
        }

        System.out.println("[에러 출력 켬] 순서대로 " + seqOn + "ms / 일꾼 4명 " + parOn + "ms");
        System.out.println("[에러 출력 끔] 순서대로 " + seqOff + "ms / 일꾼 4명 " + parOff + "ms");
    }

    // 묶음 20개를 하나씩 순서대로 (1차 방식)
    private long sequential(FirebaseMessaging messaging, List<MulticastMessage> chunks) throws Exception {
        long start = System.nanoTime();
        for (MulticastMessage chunk : chunks) {
            messaging.sendEachForMulticast(chunk, true);
        }
        return (System.nanoTime() - start) / 1_000_000;
    }

    // 묶음 20개를 서버와 같은 스레드풀(일꾼 4명)로 동시에 (2차 방식)
    private long parallel(FirebaseMessaging messaging, List<MulticastMessage> chunks) throws Exception {
        ExecutorService executor = PushExecutorConfig.createPushExecutor(4, 100);
        long start = System.nanoTime();
        List<Future<?>> futures = new ArrayList<>();
        for (MulticastMessage chunk : chunks) {
            futures.add(executor.submit(() -> messaging.sendEachForMulticast(chunk, true)));
        }
        for (Future<?> future : futures) {
            future.get();
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        executor.shutdown();
        return ms;
    }

    private List<MulticastMessage> makeChunks() {
        List<MulticastMessage> chunks = new ArrayList<>();
        for (int from = 0; from < USERS; from += CHUNK) {
            List<String> tokens = new ArrayList<>();
            for (int i = from; i < from + CHUNK; i++) {
                tokens.add("parallel-test-token-" + i);
            }
            chunks.add(MulticastMessage.builder()
                    .addAllTokens(tokens)
                    .setNotification(Notification.builder().setTitle("측정").setBody("측정").build())
                    .build());
        }
        return chunks;
    }

    private FirebaseMessaging connect() throws IOException {
        try (FileInputStream in = new FileInputStream("../secrets/firebase-service-account.json")) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(in))
                    .build();
            FirebaseApp app = FirebaseApp.initializeApp(options, "parallel-test");
            return FirebaseMessaging.getInstance(app);
        }
    }
}