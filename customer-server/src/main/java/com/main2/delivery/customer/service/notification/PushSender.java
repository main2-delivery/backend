package com.main2.delivery.customer.service.notification;

import java.util.List;

// 푸시를 "어떻게" 보내는지에 대한 약속 (인터페이스)
// 인터페이스에는 메서드 이름·매개변수·반환형만 적고, 실제 내용은 구현 클래스가 채움
// 인터페이스 메서드는 자동으로 public abstract (안 써도 됨)
// 이걸 쓰는 쪽(PushDispatcher)은 이 약속만 알고, 진짜 FCM인지 가짜인지는 모름
// → 진짜(FcmPushSender)와 테스트용 가짜(FakePushSender)를 갈아 끼울 수 있음
public interface PushSender {

    // 지금 보낼 수 있는 상태인지 (Firebase 키 파일이 없으면 false)
    boolean isEnabled();

    // 토큰 묶음 하나(최대 500개)에 같은 내용을 보내고 결과를 돌려줌
    PushResult sendChunk(PushMessage message, List<String> tokens);
}