package com.main2.delivery.owner.repository.order;

import org.springframework.stereotype.Repository;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

// 가게별 주문 접수 화면 SSE 연결 보관 (서버 메모리. 서버가 여러 대가 되면 Redis Pub/Sub·MQ 로 전달 필요)
@Repository
public class OrderSseEmitterRepository {

    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public void add(Long storeId, SseEmitter emitter) {
        emitters.computeIfAbsent(storeId, key -> new CopyOnWriteArrayList<>()).add(emitter);
    }

    public List<SseEmitter> findByStoreId(Long storeId) {
        return emitters.getOrDefault(storeId, List.of());
    }

    public Map<Long, List<SseEmitter>> findAll() {
        return emitters;
    }

    public void remove(Long storeId, SseEmitter emitter) {
        emitters.computeIfPresent(storeId, (key, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
    }
}
