package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.List;

// 측정용 가짜 발송기: FCM에 진짜로 보내지 않고, 정해진 시간만큼 기다렸다가 전부 성공 처리
// PushSender 약속을 지키니까 PushDispatcher 입장에서는 진짜와 구별이 안 됨 (다형성)
public class FakePushSender implements PushSender {

    private final long delayMs;   // 묶음 하나 보내는 데 걸리는 척할 시간 (FCM 응답 시간 흉내)

    public FakePushSender(long delayMs) {
        this.delayMs = delayMs;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public PushResult sendChunk(PushMessage message, List<String> tokens) {
        try {
            // Thread.sleep = 지금 이 코드를 돌리는 스레드를 정해진 시간 동안 멈춤
            // 멈춘 동안 CPU는 안 쓰고 기다리기만 함 → FCM 서버 응답을 기다리는 것과 같은 성질 (I/O 대기)
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            // InterruptedException = 자는 동안 다른 스레드가 "그만 일어나"(interrupt)라고 깨우면 생기는 checked 예외
            // 잡으면 interrupt 표시가 지워지므로 다시 켜 둠 → 위쪽 코드가 "중간에 멈추라는 신호가 있었다"는 걸 알 수 있게 (2차 종료 처리와 연결)
            Thread.currentThread().interrupt();
            return new PushResult(0, tokens.size(), new ArrayList<>());
        }
        return new PushResult(tokens.size(), 0, new ArrayList<>());
    }
}