package com.main2.delivery.customer.repository.coupon;

import java.time.Duration;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 선착순 쿠폰 오픈 알림 신청 (Redis)
//   coupon:{eventId}:notify            → 알림 신청한 사람 Set
//   coupon:{eventId}:notified:{phase}  → 이 단계 알림 보냈는지 (SETNX, 두 번 안 보내게)
@Repository
@RequiredArgsConstructor
public class CouponNotifyRedisRepository {
    private static final Duration TTL = Duration.ofDays(2); // 이벤트 끝나면 저절로 지워지게

    private final StringRedisTemplate redis;

    public void subscribe(Long eventId, Long userId){
        redis.opsForSet().add(notifyKey(eventId), userId.toString());
        redis.expire(notifyKey(eventId), TTL);
    }

    public void  unsubscribe(Long eventId, Long userId){
        redis.opsForSet().remove(notifyKey(eventId), userId.toString());
    }

    public boolean isSubscribed(Long eventId, Long userId){
        return Boolean.TRUE.equals(redis.opsForSet().isMember(notifyKey(eventId), userId.toString()));
    }

    public Set<String> subscribers(Long eventId){
        Set<String> members = redis.opsForSet().members(notifyKey(eventId));
        return members == null ? Set.of() : members;
    }

    // 처음 부른 쪽만 true -> 그 단계 알림은 딱 한번만 보냄
    public boolean markNotified(Long eventId, String phase){
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("coupon:" + eventId + ":notified:" + phase, "1", TTL));
    }

    private String notifyKey(Long eventId){
        return "coupon:" + eventId + ":notify";
    }
}
