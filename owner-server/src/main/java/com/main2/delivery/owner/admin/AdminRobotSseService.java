package com.main2.delivery.owner.admin;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.main2.delivery.core.event.RobotLocation;

import lombok.extern.slf4j.Slf4j;

// 관리자 관제 화면 SSE (#53). 이벤트: robot-location (로봇 위치, 움직이는 로봇마다 1초에 한 번)
// 관리자는 모든 로봇을 보니까 가게별로 나눌 필요 없이 목록 하나
// CopyOnWriteArrayList: Redis 수신 스레드가 보내는 중에 다른 요청 스레드가 연결을 추가·삭제해도 안전
//   (추가·삭제 때 통째로 복사하지만, 관리자 화면은 몇 개뿐이라 부담 없음)
// 서버 메모리에 보관 → 업주 서버가 여러 대가 돼도 각 서버가 Redis를 구독하니 자기 연결에만 보내면 됨
@Slf4j
@Service
public class AdminRobotSseService {

    private static final long TIMEOUT_MS = 30 * 60 * 1000L;   // 주문 SSE와 같게. 끊기면 브라우저가 알아서 재연결

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitter.complete());
        emitter.onError(e -> emitters.remove(emitter));
        emitters.add(emitter);   // 정리 콜백을 먼저 걸고 추가 (반대면 그 사이 끊긴 연결이 목록에 남을 수 있음)
        send(emitter, "connected", "ok");   // 연결 직후 한 번 보내야 브라우저가 연결 성공을 바로 앎
        return emitter;
    }

    // 보는 관리자가 없으면 Redis 메시지를 JSON으로 바꾸지도 않게 (구독자가 먼저 확인)
    public boolean hasSubscribers() {
        return !emitters.isEmpty();
    }

    // 보내기 실패 = 끊긴 연결이라 정리
    public void push(RobotLocation location) {
        for (SseEmitter emitter : emitters) {
            if (!send(emitter, "robot-location", location)) {
                emitters.remove(emitter);
            }
        }
    }

    // 15초마다 빈 신호 (로봇이 다 쉬고 있어도 중간 장비가 연결을 끊지 않게 + 죽은 연결 정리)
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

    private boolean send(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
            return true;
        } catch (IOException | IllegalStateException e) {
            log.debug("관리자 SSE 전송 실패 event={} : {}", eventName, e.getMessage());
            return false;
        }
    }
}
