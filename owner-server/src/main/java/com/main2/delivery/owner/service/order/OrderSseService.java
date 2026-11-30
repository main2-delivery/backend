package com.main2.delivery.owner.service.order;

import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.repository.order.OrderSseEmitterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;

// 점주 주문 접수 화면 SSE (active-orders: 연결 직후 진행 중 주문, new-order: 새 주문, order-status: 상태 변경)
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderSseService {

    private static final long TIMEOUT_MS = 30 * 60 * 1000L;

    private final OrderSseEmitterRepository emitterRepository;

    // 구독: 연결 직후 진행 중 주문을 한 번 보내서 재연결해도 밀린 주문을 놓치지 않게 한다
    public SseEmitter subscribe(Long storeId, List<OwnerOrderResponseDto> activeOrders) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        emitterRepository.add(storeId, emitter);
        emitter.onCompletion(() -> emitterRepository.remove(storeId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> emitterRepository.remove(storeId, emitter));
        send(emitter, "active-orders", activeOrders);
        return emitter;
    }

    // 이 가게를 보고 있는 화면 전부에 전달 (보내기 실패 = 끊긴 연결이라 정리)
    public void push(Long storeId, String eventName, Object data) {
        for (SseEmitter emitter : emitterRepository.findByStoreId(storeId)) {
            if (!send(emitter, eventName, data)) {
                emitterRepository.remove(storeId, emitter);
            }
        }
    }

    // 15초마다 빈 신호 (중간 장비가 연결을 끊지 않게 + 죽은 연결 정리)
    @Scheduled(fixedRate = 15_000)
    public void heartbeat() {
        emitterRepository.findAll().forEach((storeId, list) -> list.forEach(emitter -> {
            try {
                emitter.send(SseEmitter.event().comment("ping"));
            } catch (IOException | IllegalStateException e) {
                emitterRepository.remove(storeId, emitter);
            }
        }));
    }

    private boolean send(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
            return true;
        } catch (IOException | IllegalStateException e) {
            log.debug("점주 SSE 전송 실패 event={} : {}", eventName, e.getMessage());
            return false;
        }
    }
}
