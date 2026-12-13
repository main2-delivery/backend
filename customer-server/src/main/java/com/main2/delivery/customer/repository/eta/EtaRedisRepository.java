package com.main2.delivery.customer.repository.eta;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.main2.delivery.customer.service.eta.EtaEwma;

import lombok.RequiredArgsConstructor;
import lombok.val;

// 도착 예측 보정 (Redis, DUDU-41)
//   eta:factor:{storeId} → 가게 보정값 (없으면 1.0)
//   eta:count:{storeId}  → 학습한 배달 수
//   eta:base:{orderId}   → 고객에게 출발할 때의 예측(초). 배달 완료 때 실제와 비교하고 지움
@Repository 
@RequiredArgsConstructor 
public class EtaRedisRepository {
    private static final Duration BASE_TTL = Duration.ofHours(6);   // 완료 이벤트를 못 받아도 남지 않게

    private final StringRedisTemplate redis;

    public double factor(Long storeId){
        String value = redis.opsForValue().get(factorKey(storeId));
        return value == null ? EtaEwma.DEFAULT_FACTOR : Double.parseDouble(value);
    }

    public long saveFactor(Long storeId, double factor){
        redis.opsForValue().set(factorKey(storeId), String.valueOf(factor));
        Long count = redis.opsForValue().increment(countKey(storeId));
        return count == null ? 0 : count;
    }

    // 처음 한 번만 기록(1초마다 불려도 첫 값 유지)
    public void saveBaseIfAbsent(Long orderId, long predictedSeconds){
        redis.opsForValue().setIfAbsent(baseKey(orderId), String.valueOf(predictedSeconds), BASE_TTL);
    }

    // 꺼내면서 지움 (없으면 null)
    public Long takeBase(Long orderId){
        String value = redis.opsForValue().getAndDelete(baseKey(orderId));
        return value == null ? null : Long.valueOf(value);
    }

    private String factorKey(Long storeId){
        return "eta:factor:" + storeId; 
    }

    private String countKey(Long storeId){
        return "eta:count:" + storeId;
    }

    private String baseKey(Long orderId){
        return "eta:base:" + orderId;
    }
}
