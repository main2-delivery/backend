package com.main2.delivery.customer.repository.coupon;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 선착순 쿠폰 대기열 (Redis)
//   coupon:{eventId}:queue        → 줄 (ZSET, 점수 = 들어온 순번 → 먼저 온 사람이 앞)
//   coupon:{eventId}:queue:seq    → 들어온 순번 카운터
//   coupon:{eventId}:queue:result → 처리 결과 (Hash, userId → ISSUED / 실패 코드)
//   coupon:queue:active           → 줄이 있는 이벤트 목록 (스케줄러가 여기만 돎)
@Repository
@RequiredArgsConstructor
public class CouponQueueRedisRepository {

    private static final String ACTIVE = "coupon:queue:active";
    private static final Duration RESULT_TTL = Duration.ofHours(1);

    private final StringRedisTemplate redis;

    // 줄 서기 (이미 서 있으면 자리 그대로 → 새로고침해도 순서 안 밀림)
    public void enter(Long eventId, Long userId) {
        Long seq = redis.opsForValue().increment(seqKey(eventId));
        redis.opsForZSet().addIfAbsent(queueKey(eventId), userId.toString(), seq == null ? 0 : seq);
        redis.opsForSet().add(ACTIVE, eventId.toString());
    }

    // 여러 명 한 번에 줄 세우기 (시연 러시 가상 사용자). 순번 범위를 한 번에 받아 ZADD 한 번으로
    public void enterAll(Long eventId, List<Long> userIds) {
        if (userIds.isEmpty()) {
            return;
        }
        Long last = redis.opsForValue().increment(seqKey(eventId), userIds.size());
        long seq = (last == null ? userIds.size() : last) - userIds.size();
        Set<ZSetOperations.TypedTuple<String>> tuples = new LinkedHashSet<>();
        for (Long id : userIds) {
            tuples.add(ZSetOperations.TypedTuple.of(id.toString(), (double) ++seq));
        }
        redis.opsForZSet().add(queueKey(eventId), tuples);
        redis.opsForSet().add(ACTIVE, eventId.toString());
    }

    // 내 앞에 몇 명 (0부터). 줄에 없으면 null
    public Long rank(Long eventId, Long userId) {
        return redis.opsForZSet().rank(queueKey(eventId), userId.toString());
    }

    public long size(Long eventId) {
        Long size = redis.opsForZSet().zCard(queueKey(eventId));
        return size == null ? 0 : size;
    }

    // 줄 맨 앞에서 count 명 꺼내기 (ZPOPMIN: 꺼내기와 지우기가 한 번에 → 서버가 여러 대여도 한 사람을 두 번 처리 안 함)
    public List<Long> pop(Long eventId, int count) {
        Set<ZSetOperations.TypedTuple<String>> popped = redis.opsForZSet().popMin(queueKey(eventId), count);
        List<Long> users = new ArrayList<>();
        if (popped != null) {
            for (ZSetOperations.TypedTuple<String> t : popped) {
                if (t.getValue() != null) {
                    users.add(Long.valueOf(t.getValue()));
                }
            }
        }
        return users;
    }

    public Set<Long> activeEvents() {
        Set<String> ids = redis.opsForSet().members(ACTIVE);
        Set<Long> result = new HashSet<>();
        if (ids != null) {
            ids.forEach(id -> result.add(Long.valueOf(id)));
        }
        return result;
    }

    public void saveResult(Long eventId, Long userId, String result) {
        redis.opsForHash().put(resultKey(eventId), userId.toString(), result);
        redis.expire(resultKey(eventId), RESULT_TTL);
    }

    public String result(Long eventId, Long userId) {
        Object value = redis.opsForHash().get(resultKey(eventId), userId.toString());
        return value == null ? null : value.toString();
    }

    private String queueKey(Long eventId) {
        return "coupon:" + eventId + ":queue";
    }

    private String seqKey(Long eventId) {
        return "coupon:" + eventId + ":queue:seq";
    }

    private String resultKey(Long eventId) {
        return "coupon:" + eventId + ":queue:result";
    }
}