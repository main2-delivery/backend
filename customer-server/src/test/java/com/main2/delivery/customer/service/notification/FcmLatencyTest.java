package com.main2.delivery.customer.service.notification;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;

// 진짜 Firebase 서버의 응답 시간 재기
// dry run = Firebase가 "검사만 하고 실제로는 안 보냄" → 폰이 없어도 되고, 아무 폰도 안 울림
// 가짜 토큰이라 결과는 전부 "잘못된 토큰"(실패)으로 오지만, 걸린 시간은 진짜 왕복 시간
@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class FcmLatencyTest {

    private static final int ROUNDS = 5;

    @Test
    @DisplayName("진짜 FCM 응답 시간: 토큰 1개 / 100개 / 500개")
    void measure() throws Exception {
        FirebaseMessaging messaging = connect();

        int[] sizes = {1, 100, 500};
        for (int size : sizes) {
            List<String> tokens = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                tokens.add("latency-test-token-" + i);
            }
            MulticastMessage message = MulticastMessage.builder()
                    .addAllTokens(tokens)
                    .setNotification(Notification.builder().setTitle("측정").setBody("측정").build())
                    .build();

            // 첫 번째 호출은 연결 준비(인증 등) 때문에 느려서 재지 않고 버림 (워밍업)
            messaging.sendEachForMulticast(message, true);

            long total = 0;
            BatchResponse last = null;
            for (int round = 0; round < ROUNDS; round++) {
                long start = System.nanoTime();
                last = messaging.sendEachForMulticast(message, true);   // true = dry run (실제로 안 보냄)
                total += (System.nanoTime() - start) / 1_000_000;
            }
            com.google.firebase.messaging.FirebaseMessagingException error = last.getResponses().get(0).getException();
            System.out.println("[FCM 토큰 " + size + "개] 평균 " + (total / ROUNDS) + "ms"
                    + " (성공 " + last.getSuccessCount() + ", 실패 " + last.getFailureCount() + ")"
                    + " 이유1(MessagingErrorCode)=" + error.getMessagingErrorCode()
                    + " 이유2(ErrorCode)=" + error.getErrorCode()
                    + " HTTP상태=" + (error.getHttpResponse() == null ? "없음" : error.getHttpResponse().getStatusCode()));
        }
    }

    // 서버 코드(FcmPushSender.init)와 같은 방식으로 Firebase 연결
    // 테스트는 customer-server 폴더에서 돌아서 키 파일 경로가 ../secrets/...
    // 이름("latency-test")을 따로 붙여서 서버용 연결과 안 섞이게 함
    private FirebaseMessaging connect() throws IOException {
        try (FileInputStream in = new FileInputStream("../secrets/firebase-service-account.json")) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(in))
                    .build();
            FirebaseApp app = FirebaseApp.initializeApp(options, "latency-test");
            return FirebaseMessaging.getInstance(app);
        }
    }
}