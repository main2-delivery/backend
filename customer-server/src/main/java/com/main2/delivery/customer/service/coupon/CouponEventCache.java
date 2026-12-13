package com.main2.delivery.customer.service.coupon;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;

import lombok.RequiredArgsConstructor;

// 쿠폰 이벤트 정보 10초 캐시 (DUDU-41). 이름·기간·할인액은 거의 안 바뀜
// → 발급 요청마다 DB 조회하지 않음. 수량은 Redis 가 관리하므로 issuedCount 는 여기서 안 씀
@Component
@RequiredArgsConstructor
public class CouponEventCache {

    private static final long TTL_MILLIS = 10_000;

    private final CouponEventRepository couponEventRepository;
    private final Map<Long, Cached> cache = new ConcurrentHashMap<>();

    public CouponEventEntity get(Long eventId) {
        long now = System.currentTimeMillis();
        Cached cached = cache.get(eventId);
        if (cached != null && cached.expiresAt() > now) {
            return cached.event();
        }
        CouponEventEntity event = couponEventRepository.findById(eventId)
                .orElseThrow(() -> new BusinessException(CouponErrorCode.COUPON_EVENT_NOT_FOUND));
        cache.put(eventId, new Cached(event, now + TTL_MILLIS));
        return event;
    }

    private record Cached(CouponEventEntity event, long expiresAt) {}
}