package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 토큰 전체를 500개씩 잘라서 → 스레드풀 일꾼들이 "동시에" 보내게 하고 → 결과를 합치는 클래스
// 1차: for문 안에서 하나 보내고 기다리고, 하나 보내고 기다리고 (순서대로)
// 2차: for문에서는 일을 줄에 세워 두기만 하고, 기다리는 건 다 세운 "다음에" 한꺼번에
@Slf4j
@Component
@RequiredArgsConstructor
public class PushDispatcher {

    public static final int MULTICAST_LIMIT = 500;

    private final PushSender pushSender;
    // 스프링 보관함에 있는 스레드풀 (PushExecutorConfig.pushExecutor가 만든 것)
    // 필드 이름을 @Bean 메서드 이름(pushExecutor)과 똑같이 맞춰 둠 → 스프링이 이름으로도 찾아 줌
    private final ExecutorService pushExecutor;

    public PushResult dispatch(PushMessage message, List<String> tokens) {

        // [1] 묶음마다 일을 만들어서 스레드풀에 맡김 (submit)
        // submit은 기다리지 않고 바로 Future(나중에 결과 받을 영수증)를 돌려줌
        List<Future<PushResult>> futures = new ArrayList<>();
        List<Integer> chunkSizes = new ArrayList<>();   // 묶음이 통째로 실패했을 때 실패 수를 세려고 크기를 기억

        for (int from = 0; from < tokens.size(); from += MULTICAST_LIMIT) {
            int to = Math.min(from + MULTICAST_LIMIT, tokens.size());
            List<String> chunk = new ArrayList<>(tokens.subList(from, to));   // 묶음 복사 (일꾼마다 자기 것만 갖게)

            futures.add(pushExecutor.submit(new PushChunkTask(pushSender, message, chunk)));
            chunkSizes.add(chunk.size());
        }

        // [2] 영수증을 하나씩 내밀고 결과 받기 (get)
        // get = 그 일이 끝날 때까지 기다렸다가 결과를 꺼냄
        // 일들은 [1]에서 이미 동시에 돌고 있으니까, 여기서 기다리는 시간은 "제일 늦게 끝나는 일" 정도
        // ※ [1] for문 안에서 submit 바로 다음에 get을 하면? → 하나 끝날 때까지 기다리니까 다시 순서대로가 됨
        int success = 0;
        int failure = 0;
        List<String> expiredTokens = new ArrayList<>();

        for (int i = 0; i < futures.size(); i++) {
            try {
                PushResult result = futures.get(i).get();
                // 합치기는 이 스레드 하나만 함 → 여러 스레드가 같은 변수를 건드리지 않아서 안전
                success += result.success();
                failure += result.failure();
                expiredTokens.addAll(result.expiredTokens());

            } catch (ExecutionException e) {
                // 일꾼 쪽에서 예상 못 한 에러가 남 → 진짜 원인은 e.getCause() 안에 들어 있음
                log.warn("푸시 묶음 작업 실패", e.getCause());
                failure += chunkSizes.get(i);

            } catch (InterruptedException e) {
                // 기다리는 중에 "그만 멈춰"(interrupt) 신호를 받음 (서버 종료 등)
                // 신호를 지우지 않고 다시 켜 두고 반복을 멈춤
                Thread.currentThread().interrupt();
                break;
            }
        }
        return new PushResult(success, failure, expiredTokens);
    }
}