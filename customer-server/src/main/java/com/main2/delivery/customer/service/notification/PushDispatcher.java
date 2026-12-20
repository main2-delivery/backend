package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

// 토큰 전체를 500개씩 잘라서 PushSender에 넘기고 결과를 합치는 클래스
// 1차: 묶음을 하나씩 "순서대로" 보냄
// 2차: 이 클래스만 고쳐서 여러 스레드가 동시에 보내게 바꿈
@Component
@RequiredArgsConstructor   // final 필드를 받는 생성자를 롬복이 만들어 줌 → 스프링이 그 생성자로 PushSender를 넣어 줌 (생성자 주입)
public class PushDispatcher {

    // FCM multicast 한 번에 보낼 수 있는 최대 기기 수 (FCM 규칙)
    public static final int MULTICAST_LIMIT = 500;

    // 타입은 인터페이스(PushSender)
    // 서버에서는 FcmPushSender가, 테스트에서는 FakePushSender가 들어옴 (다형성)
    private final PushSender pushSender;

    public PushResult dispatch(PushMessage message, List<String> tokens) {
        int success = 0;
        int failure = 0;
        List<String> expiredTokens = new ArrayList<>();

        // from = 이번 묶음의 시작 위치. 0, 500, 1000 ... 으로 500씩 늘어남
        for (int from = 0; from < tokens.size(); from += MULTICAST_LIMIT) {
            // to = 이번 묶음의 끝 위치 (마지막 묶음은 500개가 안 될 수 있어서 둘 중 작은 값)
            int to = Math.min(from + MULTICAST_LIMIT, tokens.size());

            // subList(from, to) = 원본 리스트의 from ~ to-1 구간을 "보여 주는 창문"
            // 창문은 원본과 연결돼 있어서 원본이 바뀌면 같이 꼬임
            // → new ArrayList<>(...)로 복사해서 이 묶음만의 독립된 리스트로 만듦 (2차에서 다른 스레드에 넘길 거라 중요)
            List<String> chunk = new ArrayList<>(tokens.subList(from, to));

            // 묶음 하나 보내기. 응답이 올 때까지 여기서 멈춰 있음 → 묶음이 20개면 20번 기다림
            PushResult result = pushSender.sendChunk(message, chunk);

            // 결과 합치기
            success += result.success();
            failure += result.failure();
            expiredTokens.addAll(result.expiredTokens());
        }
        return new PushResult(success, failure, expiredTokens);
    }
}