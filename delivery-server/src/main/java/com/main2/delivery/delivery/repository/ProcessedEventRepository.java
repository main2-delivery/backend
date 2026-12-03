package com.main2.delivery.delivery.repository;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 다른 서버에서 받은 이벤트 처리 기록 (같은 eventId 는 한 번만 처리)
@Repository 
@RequiredArgsConstructor 
public class ProcessedEventRepository {
    private static final Duration TTL = Duration.ofDays(1);

    private final StringRedisTemplate redis;

    // 처음 받은 eventId 면 true, 이미 처리했으면 false (SETNX)
    public boolean markProcessed(String eventId){
        Boolean first = redis.opsForValue().setIfAbsent("delivery:event:processed:" + eventId, "1", TTL);
        return Boolean.TRUE.equals(first);
    }

    // 처리 중 실패하면 기록을 지워 재시도가 다시 처리할 수 있게
    public void unmark(String eventId) {
        redis.delete("delivery:event:processed:" + eventId);
    }
}
