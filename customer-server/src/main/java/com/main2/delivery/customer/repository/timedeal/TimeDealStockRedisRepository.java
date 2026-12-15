package com.main2.delivery.customer.repository.timedeal;

import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 타임딜 선착순 수량 (Redis, DUDU-113)
//   timedeal:{dealId}:stock   → 남은 수량
//   timedeal:{dealId}:buyers  → 성공한 사람 Hash (userId → orderId). 1인 1개 + 같은 주문 재시도 구분
//   timedeal:{dealId}:rejects → 가게별 거절 횟수 Hash (storeId → 횟수)
// "확인 + 차감"을 Lua 스크립트 하나로 → 실행 중 다른 요청이 끼어들 수 없음
@Repository
@RequiredArgsConstructor
public class TimeDealStockRedisRepository {

    public static final long SUCCESS = 1;
    public static final long ALREADY_MINE = 2;
    public static final long SOLD_OUT = 0;
    public static final long ALREADY_BOUGHT = -1;
    public static final long NOT_READY = -3;

    // KEYS[1]=수량, KEYS[2]=성공자 Hash, ARGV[1]=userId, ARGV[2]=orderId
    private static final DefaultRedisScript<Long> CLAIM = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return -3 end
            local owner = redis.call('HGET', KEYS[2], ARGV[1])
            if owner then
                if owner == ARGV[2] then return 2 end
                return -1
            end
            if tonumber(redis.call('GET', KEYS[1])) <= 0 then return 0 end
            redis.call('DECR', KEYS[1])
            redis.call('HSET', KEYS[2], ARGV[1], ARGV[2])
            return 1
            """, Long.class);

    // 승인 실패 시 되돌리기: 이 주문으로 잡은 경우만 빼고 수량 +1 (두 번 불려도 한 번만)
    private static final DefaultRedisScript<Long> ROLLBACK = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[2], ARGV[1]) == ARGV[2] then
                redis.call('HDEL', KEYS[2], ARGV[1])
                redis.call('INCR', KEYS[1])
                return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public long tryClaim(Long dealId, Long userId, Long orderId) {
        Long result = redis.execute(CLAIM, List.of(stockKey(dealId), buyersKey(dealId)),
                userId.toString(), orderId.toString());
        return result == null ? NOT_READY : result;
    }

    public void rollback(Long dealId, Long userId, Long orderId) {
        redis.execute(ROLLBACK, List.of(stockKey(dealId), buyersKey(dealId)),
                userId.toString(), orderId.toString());
    }

    // 타임딜 등록 때 수량 세팅
    public void reset(Long dealId, int quantity) {
        redis.delete(List.of(stockKey(dealId), buyersKey(dealId), rejectsKey(dealId)));
        redis.opsForValue().set(stockKey(dealId), String.valueOf(quantity));
    }

    // 다 팔렸는지 (키가 없으면 마감으로 봄)
    public boolean isSoldOut(Long dealId) {
        String value = redis.opsForValue().get(stockKey(dealId));
        return value == null || Integer.parseInt(value) <= 0;
    }

    // 이번 타임딜에 이미 성공했는지
    public boolean hasBought(Long dealId, Long userId) {
        return redis.opsForHash().hasKey(buyersKey(dealId), userId.toString());
    }

    // 이 주문으로 이미 잡아 둔 몫인지 (승인 재시도)
    public boolean isOwner(Long dealId, Long userId, Long orderId) {
        Object owner = redis.opsForHash().get(buyersKey(dealId), userId.toString());
        return owner != null && owner.toString().equals(orderId.toString());
    }

    // 가게 거절 횟수 +1
    public void addReject(Long dealId, Long storeId) {
        redis.opsForHash().increment(rejectsKey(dealId), storeId.toString(), 1);
    }

    // 남은 수량 (테스트·운영 확인용, 키가 없으면 null)
    public Integer remaining(Long dealId) {
        String value = redis.opsForValue().get(stockKey(dealId));
        return value == null ? null : Integer.valueOf(value);
    }

    // 성공한 사람 수 (테스트용)
    public long buyerCount(Long dealId) {
        Long size = redis.opsForHash().size(buyersKey(dealId));
        return size == null ? 0 : size;
    }

    public void clear(Long dealId) {
        redis.delete(List.of(stockKey(dealId), buyersKey(dealId), rejectsKey(dealId)));
    }

    private String stockKey(Long dealId) {
        return "timedeal:" + dealId + ":stock";
    }

    private String buyersKey(Long dealId) {
        return "timedeal:" + dealId + ":buyers";
    }

    private String rejectsKey(Long dealId) {
        return "timedeal:" + dealId + ":rejects";
    }
}