package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// 측정용 가짜 발송기: 정해진 시간만큼 기다렸다가 전부 성공 처리
// 2차 추가: 어느 스레드가 보냈는지 이름을 적어 둠 → push-worker-1, 2 ... 가 나눠서 했는지 눈으로 확인
public class FakePushSender implements PushSender {

    private final long delayMs;
    // 여러 일꾼 스레드가 동시에 이름을 적는 리스트
    // 그냥 ArrayList에 동시에 add하면 깨질 수 있어서 synchronizedList로 감쌈 (3차에서 직접 깨지는 걸 봄)
    private final List<String> threadNames = Collections.synchronizedList(new ArrayList<>());

    public FakePushSender(long delayMs) {
        this.delayMs = delayMs;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public PushResult sendChunk(PushMessage message, List<String> tokens) {
        threadNames.add(Thread.currentThread().getName());   // 지금 이 일을 하는 스레드 이름
        try {
            Thread.sleep(delayMs);   // FCM 응답 기다리는 척
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PushResult(0, tokens.size(), new ArrayList<>());
        }
        return new PushResult(tokens.size(), 0, new ArrayList<>());
    }

    public List<String> getThreadNames() {
        return threadNames;
    }
}