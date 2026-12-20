package com.main2.delivery.customer.service.notification;

import java.util.List;
import java.util.concurrent.Callable;

// 일꾼 스레드한테 맡길 "일 한 건" = 묶음 하나(최대 500개) 보내기
// Callable<PushResult> = "이 일은 끝나면 PushResult를 돌려준다"는 약속 (인터페이스)
//   콜센터 예제(p.50)의 CallTask는 Runnable이었음 → Runnable은 결과를 못 돌려줌
//   우리는 묶음마다 성공 수를 받아야 해서 Callable을 씀
public class PushChunkTask implements Callable<PushResult> {

    private final PushSender sender;      // 누가 보낼지 (서버: Fcm, 테스트: Fake)
    private final PushMessage message;    // 뭘 보낼지 (record라 여러 일꾼이 같이 읽어도 안전)
    private final List<String> tokens;    // 이 일만의 토큰 묶음 (복사본)

    public PushChunkTask(PushSender sender, PushMessage message, List<String> tokens) {
        this.sender = sender;
        this.message = message;
        this.tokens = tokens;
    }

    // 일꾼 스레드가 이 메서드를 실행함 (Runnable의 run()과 같은 자리)
    @Override
    public PushResult call() {
        return sender.sendChunk(message, tokens);
    }
}