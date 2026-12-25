package com.main2.delivery.customer.service.coupon;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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

// 시연용 "3만 명 동시 접속" 재현 (DEMO_RUSH_ENABLED=true 일 때만 생김, 기본 꺼짐)
// - 시연 전용 쿠폰 이벤트(1만 장)를 새로 만들고, 가상 사용자 29,999명(음수 ID)을 보냄
//   6,000명은 시작하자마자(진짜 사용자보다 먼저) 줄에 서고 → 나는 약 6,000번째 → 1만 장 안이라 받음
//   나머지는 2초 동안 내 뒤로 들어옴 → 1만 명째부터는 마감 안내
// - 대기열(COUPON_QUEUE_ENABLED)이 켜져 있으면 같은 줄에 서고 CouponQueueService 가 처리·집계
// - 가상 사용자도 진짜 쿠폰 받기와 같은 Redis Lua(tryIssue)로 판정 → 재고 차감·마감이 진짜로 일어남
// - 가상 사용자는 회원이 아니라 Redis에서만 판정하고 DB에는 저장하지 않음. 진짜 사용자는 평소 /issue 그대로
// - 테스트 헤더(X-Test-User-Id)를 쓰지 않아서 남의 계정으로 요청할 수 없음
// - 진행 상황은 Redis Hash(demo:rush:{eventId})에 기록 → 서버가 여러 대여도 같은 값
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.coupon.demo-rush.enabled", havingValue = "true")
public class DemoRushService {

    public static final int VIRTUAL_USERS = 29_999;       // + 진짜 사용자 1명 = 3만 명
    private static final int STOCK = 10_000;              // 선착순 1만 장
    private static final int EARLY_USERS = 6_000;         // 나보다 먼저 줄에 서 있는 인원 (시작하자마자) → 나는 약 6,000번째
    private static final long REST_DELAY_MILLIS = 1_000;  // 나머지는 1초 뒤부터 (내가 줄 설 틈. 앱이 시작 → 화면 열기 → 줄 서기까지 0.5초쯤)
    private static final long ARRIVAL_MILLIS = 2_000;     // 2초 동안 내 뒤로 들어옴
    private static final long TICK_MILLIS = 50;           // 50ms마다 한 묶음씩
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
        // 한 번에 하나만 (90초 뒤 키가 저절로 사라짐. 3만 명을 초당 600명이면 약 50초)
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(RUNNING_KEY, "1", Duration.ofSeconds(90)))) {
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

    // 6,000명은 바로(진짜 사용자가 줄 서기 전) 도착, 나머지는 1초 뒤부터 2초 동안 50ms마다 나눠서 도착
    private void scheduleArrivals(Long eventId) {
        int early = Math.min(EARLY_USERS, VIRTUAL_USERS);
        arrive(eventId, 0, early);
        int rest = VIRTUAL_USERS - early;
        long ticks = ARRIVAL_MILLIS / TICK_MILLIS;
        for (long t = 0; t < ticks; t++) {
            int from = early + (int) (rest * t / ticks);
            int to = early + (int) (rest * (t + 1) / ticks);
            arrivals.schedule(() -> arrive(eventId, from, to), REST_DELAY_MILLIS + t * TICK_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    // 가상 사용자 from ~ to-1 도착 (ID는 음수 → 진짜 회원과 절대 안 겹침)
    private void arrive(Long eventId, int from, int to) {
        if (to <= from) {
            return;
        }
        redis.opsForHash().increment(statusKey(eventId), "arrived", to - from);
        List<Long> users = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) {
            users.add(-(i + 1L));
        }
        if (queueEnabled) {
            queueRepository.enterAll(eventId, users);   // 같은 줄에 한 번에 (처리·집계는 CouponQueueService)
        } else {
            users.forEach(userId -> workers.submit(() -> issueVirtual(eventId, userId)));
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