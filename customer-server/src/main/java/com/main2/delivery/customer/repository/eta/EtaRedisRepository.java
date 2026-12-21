package com.main2.delivery.customer.repository.eta;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.main2.delivery.customer.service.eta.EtaEwma;
import com.main2.delivery.customer.service.eta.EtaVariant;

import lombok.RequiredArgsConstructor;

// 도착 예측 보정 (Redis, DUDU-41)
//   eta:factor:{p1|p2|p3}:{storeId} → 방식별 가게 보정값 (없으면 1.0)
//   eta:count:{p1|p2|p3}:{storeId}  → 방식별 학습한 배달 수
//   eta:base:{orderId} (Hash)       → 고객에게 출발할 때의 예측 p1·p2·p3(초) + 남은 횡단보도 수 cw. 배달 완료 때 꺼내고 지움
@Repository
@RequiredArgsConstructor
public class EtaRedisRepository {

    private static final Duration BASE_TTL = Duration.ofHours(6);   // 완료 이벤트를 못 받아도 남지 않게
    private static final String CROSSWALKS = "cw";
    private static final String STARTED_AT = "at";

    private final StringRedisTemplate redis;

    // 출발할 때 예측 묶음
    public record Base(Map<EtaVariant, Double> predictions, int crosswalks, Instant startedAt) {
    }

    public double factor(EtaVariant variant, Long storeId) {
        String value = redis.opsForValue().get(factorKey(variant, storeId));
        return value == null ? EtaEwma.DEFAULT_FACTOR : Double.parseDouble(value);
    }

    public long saveFactor(EtaVariant variant, Long storeId, double factor) {
        redis.opsForValue().set(factorKey(variant, storeId), String.valueOf(factor));
        Long count = redis.opsForValue().increment(countKey(variant, storeId));
        return count == null ? 0 : count;
    }

    // 처음 한 번만 기록 (필드마다 HSETNX → 1초마다 불려도 첫 값 유지)
    public void saveBaseIfAbsent(Long orderId, Map<EtaVariant, Double> predictions, int crosswalks, Instant measuredAt) {
        String key = baseKey(orderId);
        predictions.forEach((variant, seconds) ->
                redis.opsForHash().putIfAbsent(key, variant.key(), String.valueOf(seconds)));
        redis.opsForHash().putIfAbsent(key, CROSSWALKS, String.valueOf(crosswalks));
        if (measuredAt != null) {
            redis.opsForHash().putIfAbsent(key, STARTED_AT, String.valueOf(measuredAt.toEpochMilli()));
        }
        redis.expire(key, BASE_TTL);
    }

    // 꺼내면서 지움. 없거나 다른 요청이 먼저 지웠으면 null → 완료 이벤트가 두 번 와도 학습은 한 번
    public Base takeBase(Long orderId) {
        String key = baseKey(orderId);
        Map<Object, Object> raw = redis.opsForHash().entries(key);
        if (raw.isEmpty() || !Boolean.TRUE.equals(redis.delete(key))) {
            return null;
        }
        Map<EtaVariant, Double> predictions = new EnumMap<>(EtaVariant.class);
        for (EtaVariant variant : EtaVariant.values()) {
            Object value = raw.get(variant.key());
            if (value != null) {
                predictions.put(variant, Double.parseDouble(value.toString()));
            }
        }
        Object crosswalks = raw.get(CROSSWALKS);
        Object startedAt = raw.get(STARTED_AT);
        return new Base(predictions,
                crosswalks == null ? 0 : Integer.parseInt(crosswalks.toString()),
                startedAt == null ? null : Instant.ofEpochMilli(Long.parseLong(startedAt.toString())));
    }

    private String factorKey(EtaVariant variant, Long storeId) {
        return "eta:factor:" + variant.key() + ":" + storeId;
    }

    private String countKey(EtaVariant variant, Long storeId) {
        return "eta:count:" + variant.key() + ":" + storeId;
    }

    private String baseKey(Long orderId) {
        return "eta:base:" + orderId;
    }
}