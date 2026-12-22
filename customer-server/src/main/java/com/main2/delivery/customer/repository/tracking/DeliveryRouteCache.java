package com.main2.delivery.customer.repository.tracking;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.main2.delivery.core.event.DeliveryRoute;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// 배달 서버가 Redis에 저장한 배달 경로 읽기 (고객 추적 지도에 로봇 경로 표시, #53)
// 없거나 Redis 오류면 null → 앱은 경로 없이 가게·집·로봇만
@Slf4j
@Repository
@RequiredArgsConstructor
public class DeliveryRouteCache {

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public DeliveryRoute find(Long deliveryId) {
        if (deliveryId == null) {
            return null;
        }
        try {
            String json = redis.opsForValue().get(DeliveryRoute.key(deliveryId));
            return json == null ? null : jsonMapper.readValue(json, DeliveryRoute.class);
        } catch (RuntimeException e) {
            log.warn("배달 경로 읽기 실패 deliveryId={} : {}", deliveryId, e.getMessage());
            return null;
        }
    }
}