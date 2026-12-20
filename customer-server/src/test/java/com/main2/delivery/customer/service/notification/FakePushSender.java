package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class FakePushSender implements PushSender {

    private final long delayMs;
    private final AtomicInteger failLeft;   // 앞으로 몇 번 더 "잠깐 실패"할지
    private final List<String> threadNames = Collections.synchronizedList(new ArrayList<>());

    private final AtomicInteger running = new AtomicInteger(0);   // 지금 이 순간 보내고 있는 수
    private int maxRunning = 0;                                    // 동시에 보낸 수의 최댓값

    // 생성자 1: 실패 없이
    public FakePushSender(long delayMs) {
        this(delayMs, 0);   // this(...) = 같은 클래스의 다른 생성자(아래)를 부름 → 실패 0번으로
    }

    // 생성자 2: 처음 failFirstChunks번은 잠깐 실패
    public FakePushSender(long delayMs, int failFirstChunks) {
        this.delayMs = delayMs;
        this.failLeft = new AtomicInteger(failFirstChunks);
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public PushResult sendChunk(PushMessage message, List<String> tokens) {
        threadNames.add(Thread.currentThread().getName());

        int now = running.incrementAndGet();   // 들어왔으니 +1 하고 그 값을 받음
        synchronized (this) {                  // maxRunning을 여러 스레드가 동시에 고치지 않게 한 명씩만
            if (now > maxRunning) {
                maxRunning = now;
            }
        }
        try {
            Thread.sleep(delayMs);
            // getAndDecrement = 지금 값을 꺼내고 1 줄임 (여러 스레드가 동시에 해도 안 겹침)
            if (failLeft.getAndDecrement() > 0) {
                return new PushResult(0, tokens.size(), new ArrayList<>(), tokens);   // 잠깐 실패
            }
            return new PushResult(tokens.size(), 0, new ArrayList<>(), new ArrayList<>());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PushResult(0, tokens.size(), new ArrayList<>(), tokens);
        } finally {
            running.decrementAndGet();         // 나가니까 -1 (성공이든 실패든 무조건)
        }
    }

    public List<String> getThreadNames() {
        return threadNames;
    }

    public synchronized int getMaxRunning() {
        return maxRunning;
    }
}