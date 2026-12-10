package com.main2.delivery.customer.repository.coupon;

import java.util.Collection;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 선착순 쿠폰 재고 (Redis, DUDU-41)
//   coupon:{eventId}:stock  → 남은 수량
//   coupon:{eventId}:issued → 받은 사람 Set (1인 1장)
// "확인 + 차감"을 Lua 스크립트 하나로 → Redis가 스크립트를 통째로 실행하는 동안 다른 명령이 끼어들 수 없음
@Repository
@RequiredArgsConstructor
public class CouponStockRedisRepository {

    public static final long SUCCESS = 1;
    public static final long SOLD_OUT = 0;
    public static final long ALREADY_ISSUED = -1;
    public static final long NOT_READY = -3;

    // KEYS[1]=재고, KEYS[2]=받은 사람 Set, ARGV[1]=userId
    private static final DefaultRedisScript<Long> ISSUE = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return -3 end
            if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then return -1 end
            if tonumber(redis.call('GET', KEYS[1])) <= 0 then return 0 end
            redis.call('DECR', KEYS[1])
            redis.call('SADD', KEYS[2], ARGV[1])
            return 1
            """, Long.class);

    // DB 저장이 실패했을 때 되돌리기: Set에 있을 때만 빼고 재고 +1 (두 번 불려도 한 번만 되돌림)
    private static final DefaultRedisScript<Long> ROLLBACK = new DefaultRedisScript<>("""
            if redis.call('SREM', KEYS[2], ARGV[1]) == 1 then
                redis.call('INCR', KEYS[1])
                return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public long tryIssue(Long eventId, Long userId) {
        Long result = redis.execute(ISSUE, List.of(stockKey(eventId), issuedKey(eventId)), userId.toString());
        return result == null ? NOT_READY : result;
    }

    public void rollback(Long eventId, Long userId) {
        redis.execute(ROLLBACK, List.of(stockKey(eventId), issuedKey(eventId)), userId.toString());
    }

    // DB 기준으로 다시 세팅 (이벤트 등록·동기화 때). 발급이 몰리는 중이 아닐 때 부르는 운영용
    public void reset(Long eventId, int remaining, Collection<Long> issuedUserIds) {
        redis.delete(List.of(stockKey(eventId), issuedKey(eventId)));
        redis.opsForValue().set(stockKey(eventId), String.valueOf(remaining));
        if (!issuedUserIds.isEmpty()) {
            redis.opsForSet().add(issuedKey(eventId), issuedUserIds.stream().map(String::valueOf).toArray(String[]::new));
        }
    }

    // 남은 수량 (키가 없으면 null)
    public Integer remaining(Long eventId) {
        String value = redis.opsForValue().get(stockKey(eventId));
        return value == null ? null : Integer.valueOf(value);
    }

    public boolean hasIssued(Long eventId, Long userId) {
        return Boolean.TRUE.equals(redis.opsForSet().isMember(issuedKey(eventId), userId.toString()));
    }

    private String stockKey(Long eventId) {
        return "coupon:" + eventId + ":stock";
    }

    private String issuedKey(Long eventId) {
        return "coupon:" + eventId + ":issued";
    }
}