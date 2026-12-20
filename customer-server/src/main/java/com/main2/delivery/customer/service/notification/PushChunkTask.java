package com.main2.delivery.customer.service.notification;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Semaphore;

// 일꾼한테 맡길 일 한 건 = 묶음 하나 보내기
// 3차: 보내기 전에 열쇠(Semaphore)를 받고, 끝나면 반납
public class PushChunkTask implements Callable<PushResult> {

    private final PushSender sender;
    private final PushMessage message;
    private final List<String> tokens;
    private final Semaphore permits;   // 모든 일이 같이 쓰는 열쇠 묶음 (하나를 공유)

    public PushChunkTask(PushSender sender, PushMessage message, List<String> tokens, Semaphore permits) {
        this.sender = sender;
        this.message = message;
        this.tokens = tokens;
        this.permits = permits;
    }

    // throws InterruptedException = 열쇠를 기다리다가 "그만 멈춰" 신호를 받으면 에러를 위로 넘김
    // Callable의 call()은 에러를 던질 수 있게 되어 있음 (Runnable의 run()은 못 함)
    @Override
    public PushResult call() throws InterruptedException {
        permits.acquire();          // 열쇠 하나 가져가기 (없으면 여기서 기다림)
        try {
            return sender.sendChunk(message, tokens);
        } finally {
            // finally = 성공하든, 에러가 나든, return을 하든 "무조건" 실행되는 칸
            // 여기서 반납 안 하면, 에러 한 번 날 때마다 열쇠가 하나씩 사라져서 결국 아무도 못 보냄
            permits.release();      // 열쇠 반납
        }
    }
}