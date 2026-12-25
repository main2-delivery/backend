package com.main2.delivery.customer.service.coupon;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.customer.dto.coupon.CouponEventCreateRequest;
import com.main2.delivery.customer.dto.coupon.DemoRushStatus;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponQueueRedisRepository;
import com.main2.delivery.customer.repository.coupon.CouponStockRedisRepository;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 시연용 "1,000명 동시 접속" 재현 (DEMO_RUSH_ENABLED=true 일 때만 생김, 기본 꺼짐)
// - 시연 전용 쿠폰 이벤트(100장)를 새로 만들고, 가상 사용자 999명(음수 ID)을 3초 동안 나눠서 보냄
// - 가상 사용자도 진짜 쿠폰 받기와 같은 Redis Lua(tryIssue)로 판정 → 재고 차감·마감이 진짜로 일어남
// - 가상 사용자는 회원이 아니라 Redis에서만 판정하고 DB에는 저장하지 않음. 진짜 사용자는 평소 /issue 그대로
// - 테스트 헤더(X-Test-User-Id)를 쓰지 않아서 남의 계정으로 요청할 수 없음
// - 진행 상황은 Redis Hash(demo:rush:{eventId})에 기록 → 서버가 여러 대여도 같은 값
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.coupon.demo-rush.enabled", havingValue = "true")
public class DemoRushService {

    public static final int VIRTUAL_USERS = 999;          // + 진짜 사용자 1명 = 1,000명
    private static final int STOCK = 100;                 // 선착순 100장
    private static final long ARRIVAL_MILLIS = 3_000;     // 999명이 3초에 걸쳐 도착 (실제 처리는 훨씬 빠름)
    private static final long TICK_MILLIS = 30;           // 30ms마다 한 묶음씩 도착
    private static final long START_DELAY_MILLIS = 300;   // 진짜 사용자가 줄 설 틈
    private static final String RUNNING_KEY = "demo:rush:running";
    private static final Duration STATUS_TTL = Duration.ofHours(1);

    private final CouponEventService couponEventService;
    private final CouponStockRedisRepository stockRepository;
    private final StringRedisTemplate redis;
    private final CouponQueueRedisRepository queueRepository;

    // 대기열이 켜져 있으면 가상 사용자도 같은 줄에 섬 (처리·집계는 CouponQueueService)
    @Value("${ddip.coupon.queue.enabled:false}")
    private boolean queueEnabled;

    private final ScheduledExecutorService arrivals = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService workers = Executors.newFixedThreadPool(32);   // 동시에 Redis로 가는 요청 수

    public DemoRushStatus start() {
        // 한 번에 하나만 (10초 뒤 키가 저절로 사라짐)
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(RUNNING_KEY, "1", Duration.ofSeconds(10)))) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "이미 시연이 진행 중이에요. 잠시 후 다시 눌러 주세요.");
        }

        // 시연 전용 이벤트: 지금 열려 있고 10분 뒤 닫힘 (진짜 이벤트 재고는 안 건드림)
        LocalDateTime now = LocalDateTime.now();
        CouponEventCreateRequest req = new CouponEventCreateRequest();
        req.setName("[시연] 선착순 3,000원 쿠폰");
        req.setDiscountAmount(3000);
        req.setMinOrderAmount(0);
        req.setTotalQuantity(STOCK);
        req.setValidDays(1);
        req.setStartsAt(now.minusSeconds(5));
        req.setEndsAt(now.plusMinutes(10));
        Long eventId = couponEventService.create(req);

        String key = statusKey(eventId);
        redis.opsForHash().putAll(key, Map.of(
                "total", String.valueOf(VIRTUAL_USERS),
                "arrived", "0", "processed", "0", "issued", "0", "soldOut", "0"));
        redis.expire(key, STATUS_TTL);

        scheduleArrivals(eventId);
        log.info("[demo-rush] 시작 eventId={} 가상 사용자 {}명", eventId, VIRTUAL_USERS);
        return status(eventId);
    }

    public DemoRushStatus status(Long eventId) {
        Map<Object, Object> h = redis.opsForHash().entries(statusKey(eventId));
        if (h.isEmpty()) {
            throw new BusinessException(CouponErrorCode.COUPON_EVENT_NOT_FOUND);
        }
        long total = num(h, "total");
        long processed = num(h, "processed");
        return new DemoRushStatus(eventId, total, num(h, "arrived"), processed,
                num(h, "issued"), num(h, "soldOut"), stockRepository.remaining(eventId), processed >= total);
    }

    // 3초를 30ms씩 100번으로 나눠서, 매번 약 10명씩 도착시킴
    private void scheduleArrivals(Long eventId) {
        long ticks = ARRIVAL_MILLIS / TICK_MILLIS;
        for (long t = 0; t < ticks; t++) {
            int from = (int) (VIRTUAL_USERS * t / ticks);
            int to = (int) (VIRTUAL_USERS * (t + 1) / ticks);
            arrivals.schedule(() -> {
                redis.opsForHash().increment(statusKey(eventId), "arrived", to - from);
                for (int i = from; i < to; i++) {
                    long userId = -(i + 1L);   // 음수: 진짜 회원 ID와 절대 안 겹침
                    if (queueEnabled) {
                        queueRepository.enter(eventId, userId);
                    } else {
                        workers.submit(() -> issueVirtual(eventId, userId));
                    }
                }
            }, START_DELAY_MILLIS + t * TICK_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    // 가상 사용자 한 명 = 진짜 쿠폰 받기와 같은 Lua (중복 → 재고 → 차감 → 기록)
    private void issueVirtual(Long eventId, long userId) {
        String key = statusKey(eventId);
        try {
            long result = stockRepository.tryIssue(eventId, userId);
            redis.opsForHash().increment(key, result == CouponStockRedisRepository.SUCCESS ? "issued" : "soldOut", 1);
        } catch (RuntimeException e) {
            log.warn("[demo-rush] 가상 요청 실패 userId={} : {}", userId, e.getMessage());
        } finally {
            redis.opsForHash().increment(key, "processed", 1);
        }
    }

    private static long num(Map<Object, Object> h, String field) {
        Object v = h.get(field);
        return v == null ? 0 : Long.parseLong(v.toString());
    }

    private static String statusKey(Long eventId) {
        return "demo:rush:" + eventId;
    }

    @PreDestroy
    void shutdown() {
        arrivals.shutdownNow();
        workers.shutdownNow();
    }
}