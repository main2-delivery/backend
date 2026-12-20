package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 토큰을 500개씩 잘라 스레드풀로 동시에 보내고, 잠깐 실패한 기기는 한 번만 다시 보냄
@Slf4j
@Component
@RequiredArgsConstructor
public class PushDispatcher {

    public static final int MULTICAST_LIMIT = 500;
    private static final long RETRY_DELAY_MS = 500;   // 다시 보내기 전에 쉬는 시간 (Firebase가 숨 돌릴 시간)

    private final PushSender pushSender;
    private final ExecutorService pushExecutor;
    private final Semaphore pushPermits;              // PushExecutorConfig.pushPermits (열쇠 묶음)

    public PushResult dispatch(PushMessage message, List<String> tokens) {

        // [1] 전부 한 번 보내기
        PushResult first = sendAll(message, tokens);
        if (first.retryTokens().isEmpty()) {
            return first;                              // 잠깐 실패한 게 없으면 끝
        }

        // [2] 잠깐 실패한 기기만 0.5초 쉬었다가 "한 번만" 다시 보내기
        //     (계속 다시 보내면 Firebase가 바쁠 때 더 몰아붙이게 돼서 한 번으로 제한)
        log.info("잠깐 실패한 기기 {}대를 다시 보냄", first.retryTokens().size());
        try {
            Thread.sleep(RETRY_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return first;
        }
        PushResult retry = sendAll(message, first.retryTokens());

        // [3] 두 번의 결과 합치기
        //     실패 수 = 처음 실패 수 - 다시 보내서 성공한 수
        List<String> expiredTokens = new ArrayList<>(first.expiredTokens());
        expiredTokens.addAll(retry.expiredTokens());
        return new PushResult(
                first.success() + retry.success(),
                first.failure() - retry.success(),
                expiredTokens,
                retry.retryTokens());                  // 두 번째에도 실패한 기기 (기록만 하고 포기)
    }

    // 2차에서 dispatch가 하던 일 그대로: 500개씩 잘라서 맡기고(submit) → 결과 모으기(get)
    private PushResult sendAll(PushMessage message, List<String> tokens) {
        List<Future<PushResult>> futures = new ArrayList<>();
        List<Integer> chunkSizes = new ArrayList<>();

        for (int from = 0; from < tokens.size(); from += MULTICAST_LIMIT) {
            int to = Math.min(from + MULTICAST_LIMIT, tokens.size());
            List<String> chunk = new ArrayList<>(tokens.subList(from, to));
            futures.add(pushExecutor.submit(new PushChunkTask(pushSender, message, chunk, pushPermits)));
            chunkSizes.add(chunk.size());
        }

        int success = 0;
        int failure = 0;
        List<String> expiredTokens = new ArrayList<>();
        List<String> retryTokens = new ArrayList<>();

        for (int i = 0; i < futures.size(); i++) {
            try {
                PushResult result = futures.get(i).get();
                success += result.success();
                failure += result.failure();
                expiredTokens.addAll(result.expiredTokens());
                retryTokens.addAll(result.retryTokens());
            } catch (ExecutionException e) {
                log.warn("푸시 묶음 작업 실패", e.getCause());
                failure += chunkSizes.get(i);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return new PushResult(success, failure, expiredTokens, retryTokens);
    }
}