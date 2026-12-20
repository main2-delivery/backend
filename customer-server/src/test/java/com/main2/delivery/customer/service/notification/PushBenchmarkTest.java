package com.main2.delivery.customer.service.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.main2.delivery.core.entity.NotificationType;

// 대량 발송 시간 측정 (스프링·DB 없이 자바 객체만으로)
// 시간이 걸려서 평소 테스트(CI)에서는 건너뜀 → 환경 변수 PUSH_BENCH=true 일 때만 실행
@EnabledIfEnvironmentVariable(named = "PUSH_BENCH", matches = "true")
class PushBenchmarkTest {

    private static final int USERS = 10_000;   // 기기 1만 대 = 묶음 20개
    private static final long DELAY_MS = 100;  // 묶음 하나당 걸리는 척할 시간 (나중에 실제 FCM 응답 시간으로 바꿈)
    private static final int ROUNDS = 3;       // 3번 재서 평균

    @Test
    @DisplayName("1차: 묶음을 순서대로 보내면 걸리는 시간")
    void sequential() {
        // 가짜 토큰 1만 개 만들기
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < USERS; i++) {
            tokens.add("fake-token-" + i);
        }
        // 진짜 FCM 대신 가짜 발송기를 넣어서 PushDispatcher를 직접 만듦 (스프링 없이 new로)
        // PushDispatcher 생성자는 PushSender 타입을 받으니까 FakePushSender를 넣을 수 있음 (업캐스팅)
        PushDispatcher dispatcher = new PushDispatcher(new FakePushSender(DELAY_MS));
        PushMessage message = new PushMessage(NotificationType.TIMEDEAL, 1L, "측정", "측정");

        long total = 0;
        for (int round = 1; round <= ROUNDS; round++) {
            long start = System.nanoTime();
            PushResult result = dispatcher.dispatch(message, tokens);
            long ms = (System.nanoTime() - start) / 1_000_000;
            total += ms;

            System.out.println("[순차] " + round + "회: " + ms + "ms, 성공 " + result.success());
            assertThat(result.success()).isEqualTo(USERS);   // 1만 개 전부 성공했는지 확인
        }
        System.out.println("[순차] 평균: " + (total / ROUNDS) + "ms (기기 " + USERS + "대, 묶음당 " + DELAY_MS + "ms)");
    }
}