package com.main2.delivery.owner.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.event.DeliveryRoute;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// 배달 서버가 Redis에 저장한 배달 경로 읽기 (#53 관제 경로 표시)
// 여러 배달을 multiGet 한 번으로 (배달마다 따로 부르면 Redis 왕복이 배달 수만큼)
// Redis 장애·형식 오류면 경로 없이 (화면은 가게·집 핀만, 선은 직선으로)
@Slf4j
@Component
@RequiredArgsConstructor
public class DeliveryRouteReader {

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    // 배달 id → 경로. 저장된 경로가 없는 배달은 결과에 없음
    public Map<Long, DeliveryRoute> findAll(List<Long> deliveryIds) {
        Map<Long, DeliveryRoute> result = new HashMap<>();
        if (deliveryIds.isEmpty()) {
            return result;
        }
        try {
            List<String> keys = deliveryIds.stream()
                    .map(id -> DeliveryRoute.key(id))
                    .toList();
            List<String> values = redis.opsForValue().multiGet(keys);
            if (values == null) {
                return result;
            }
            for (int i = 0; i < deliveryIds.size(); i++) {
                String json = values.get(i);
                if (json != null) {
                    result.put(deliveryIds.get(i), jsonMapper.readValue(json, DeliveryRoute.class));
                }
            }
        } catch (RuntimeException e) {
            log.warn("배달 경로 읽기 실패 : {}", e.getMessage());
        }
        return result;
    }
}
