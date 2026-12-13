package com.main2.delivery.customer.service.deliveryfee;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.StoreEntity;

import lombok.RequiredArgsConstructor;

// 가게의 지금 배달팁 (DUDU-62). 가게별로 30초 동안 같은 값을 돌려줘서 화면마다 금액이 출렁이지 않게
// 서버 메모리 캐시라 서버를 여러 대로 늘리면 Redis 캐시로 옮겨야 함
@Service 
@RequiredArgsConstructor 
public class DynamicDeliveryFeeService {
    private static final long TTL_MS = 30_000;

    private final DeliveryDemandReader demandReader;
    private final DeliveryFeePolicy policy;
    private final Map<Long, Cached> cache = new ConcurrentHashMap<>();
    
    private record Cached(DeliveryFeeQuote quote, long expiresAt){
    }

    // 가게 한 곳 (장바구니·주문·가게 상세)
    public DeliveryFeeQuote quote(StoreEntity store) {
        long now = System.currentTimeMillis();
        Cached cached = cache.get(store.getId());
        // 30초 안이고, 그사이 업주가 기본 배달팁을 안 바꿨으면 같은 값
        if (cached != null && cached.expiresAt() > now && cached.quote().baseFee() == store.getDeliveryFee()) {
            return cached.quote();
        }
        DeliveryDemand demand = demandReader.read(store.getLat(), store.getLng());
        DeliveryFeeQuote quote = policy.calculate(store.getDeliveryFee(), demand.waitingOrders(), demand.idleRobots());
        cache.put(store.getId(), new Cached(quote, now + TTL_MS));
        return quote;
    }

    // 가게 여러 곳 (가게 목록·찜 목록): 캐시에 없는 가게만 모아서 수요·공급을 한 번에 조회
    public Map<Long, DeliveryFeeQuote> quoteAll(List<StoreEntity> stores) {
        long now = System.currentTimeMillis();
        Map<Long, DeliveryFeeQuote> result = new HashMap<>();
        List<StoreEntity> misses = new ArrayList<>();
        for (StoreEntity store : stores) {
            Cached cached = cache.get(store.getId());
            if (cached != null && cached.expiresAt() > now && cached.quote().baseFee() == store.getDeliveryFee()) {
                result.put(store.getId(), cached.quote());
            } else {
                misses.add(store);
            }
        }
        Map<Long, DeliveryDemand> demands = demandReader.readAll(misses);
        for (StoreEntity store : misses) {
            DeliveryDemand demand = demands.get(store.getId());
            DeliveryFeeQuote quote = policy.calculate(store.getDeliveryFee(), demand.waitingOrders(), demand.idleRobots());
            cache.put(store.getId(), new Cached(quote, now + TTL_MS));
            result.put(store.getId(), quote);
        }
        return result;
    }
}
