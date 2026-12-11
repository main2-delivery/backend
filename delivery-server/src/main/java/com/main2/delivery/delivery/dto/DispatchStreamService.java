package com.main2.delivery.delivery.service;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.main2.delivery.delivery.dto.DispatchAttemptResponse;

import lombok.extern.slf4j.Slf4j;

// 관제 화면용 배차 시도 실시간 스트림 (#111). SSE 이벤트 이름 "dispatch-attempt"
// 고객 추적 SSE는 주문별로 나누지만, 관제는 모든 배차를 한 화면에서 보니까 연결 목록 하나에 전부 보냄
@Slf4j
@Service
public class DispatchStreamService {

    private static final long TIMEOUT_MS = 30 * 60 * 1000L; // 30분 (끊기면 화면이 다시 구독)
    private static final String EVENT_NAME = "dispatch-attempt";

    // 연결 목록. 보내는 일(반복)은 자주, 연결 추가·삭제는 드물어서 CopyOnWriteArrayList
    // → 반복하는 도중에 다른 스레드가 추가·삭제해도 예외 없음
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    // 관제 화면 구독
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter)); // 정상 종료
        emitter.onTimeout(() -> emitter.complete()); // 30분 → 종료 → onCompletion
        emitter.onError(e -> emitters.remove(emitter)); // 화면이 끊음

        // 연결 직후 한 번 보내기 (첫 데이터가 와야 연결이 확정되는 환경이 있어서)
        try {
            emitter.send(SseEmitter.event().comment("connected"));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    // 시도 한 줄을 연결된 모든 관제 화면에 보냄. 실패한 연결은 정리
    public void broadcast(DispatchAttemptResponse attempt) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(EVENT_NAME).data(attempt));
            } catch (IOException | IllegalStateException e) {
                emitters.remove(emitter);
            }
        }
    }

    // 15초마다 빈 신호 → 중간에서 연결이 끊기지 않게 + 죽은 연결 정리
    @Scheduled(fixedRate = 15_000)
    public void heartbeat() {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().comment("ping"));
            } catch (IOException | IllegalStateException e) {
                emitters.remove(emitter);
            }
        }
    }
}