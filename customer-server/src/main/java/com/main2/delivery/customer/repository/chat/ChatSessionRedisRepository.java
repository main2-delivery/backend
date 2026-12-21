package com.main2.delivery.customer.repository.chat;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

// 채팅 상담 Redis
// chat:session:{userId} → 상담 한 건 (JSON). 1시간 동안 손대지 않으면 저절로 사라짐 (종료 후 30분 보관보다 넉넉히)
// chat:active           → 진행 중인 상담 (값 = userId, 점수 = 마지막 대화 시각) → 스케줄러가 오래 조용한 사람만 골라 봄
@Repository
@RequiredArgsConstructor
public class ChatSessionRedisRepository {
    private static final Duration TTL = Duration.ofHours(1);
    private static final String ACTIVE_KEY = "chat:active";

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    // 없으면 null
    public ChatSession find(Long userId) {
        String json = redis.opsForValue().get(key(userId));
        return json == null ? null : jsonMapper.readValue(json, ChatSession.class);
    }

    public void save(Long userId, ChatSession session) {
        redis.opsForValue().set(key(userId), jsonMapper.writeValueAsString(session), TTL);
    }

    // 진행 중 목록에 넣기 (이미 있으면 시각만 갱신)
    public void markActive(Long userId, long lastActivity) {
        redis.opsForZSet().add(ACTIVE_KEY, String.valueOf(userId), lastActivity);
    }

    public void removeActive(Long userId) {
        redis.opsForZSet().remove(ACTIVE_KEY, String.valueOf(userId));
    }

    // 마지막 대화가 before 보다 오래된 사람들 (= 한동안 말이 없는 사람)
    public List<Long> findIdleUserIds(long before) {
        Set<String> ids = redis.opsForZSet().rangeByScore(ACTIVE_KEY, 0, before);
        return ids == null ? List.of() : ids.stream().map(Long::valueOf).toList();
    }

    private String key(Long userId) {
        return "chat:session:" + userId;
    }
}
