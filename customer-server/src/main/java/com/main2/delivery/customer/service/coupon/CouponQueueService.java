package com.main2.delivery.customer.service.coupon;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.customer.dto.coupon.CouponQueueStatus;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.repository.coupon.CouponQueueRedisRepository;
import com.main2.delivery.customer.repository.coupon.CouponStockRedisRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 선착순 쿠폰 대기열 (COUPON_QUEUE_ENABLED=true 일 때만)
// 줄 서기 → 0.2초마다 줄 맨 앞 batch-size 명을 꺼내 기존 발급(Redis Lua → DB)으로 처리 → 결과를 Redis에 저장
// 앱은 내 순서(ZRANK)와 결과를 계속 조회해서 "나의 대기 순서"를 실제 값으로 보여 줌
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.coupon.queue.enabled", havingValue = "true")
public class CouponQueueService {

    public static final String ISSUED = "ISSUED";
    // 0.2초마다 줄 맨 앞에서 꺼내는 인원 (기본 120명 = 초당 600명 → 시연 6,000번째는 약 10초 대기)
    // yml ddip.coupon.queue.batch-size(COUPON_QUEUE_BATCH)로 코드 수정 없이 조절
    @Value("${ddip.coupon.queue.batch-size:120}")
    private int batchSize;

    private final CouponQueueRedisRepository queue;
    private final CouponEventCache couponEventCache;
    private final CouponIssueService couponIssueService;
    private final CouponStockRedisRepository stockRepository;
    private final StringRedisTemplate redis;

    // 줄 서기 (이미 결과가 있으면 다시 서지 않고 결과를 돌려줌)
    public CouponQueueStatus enter(Long userId, Long eventId) {
        CouponEventEntity event = couponEventCache.get(eventId);
        if (!event.isOpen(LocalDateTime.now())) {
            throw new BusinessException(CouponErrorCode.COUPON_EVENT_CLOSED);
        }
        if (queue.result(eventId, userId) == null) {
            queue.enter(eventId, userId);
        }
        return status(userId, eventId);
    }

    // 내 상태: 결과가 있으면 DONE, 아니면 줄에서 내 순서
    public CouponQueueStatus status(Long userId, Long eventId) {
        long waiting = queue.size(eventId);
        String result = queue.result(eventId, userId);
        if (result != null) {
            return CouponQueueStatus.done(eventId, waiting, result, message(result));
        }
        Long rank = queue.rank(eventId, userId);
        return CouponQueueStatus.waiting(eventId, rank == null ? 0 : rank + 1, waiting);   // null = 꺼내져서 처리 중
    }

    // 0.2초마다 줄 맨 앞부터 처리 (끝나고 0.2초 뒤 다음 → 처리가 밀려도 겹치지 않음)
    @Scheduled(fixedDelay = 200)
    public void drain() {
        for (Long eventId : queue.activeEvents()) {
            List<Long> users = queue.pop(eventId, batchSize);
            if (users.isEmpty()) {
                continue;
            }
            Integer left = stockRepository.remaining(eventId);
            boolean soldOut = left != null && left <= 0;   // 이미 다 나갔으면 가상 사용자는 Lua 없이 바로 마감으로 셈
            long virtualIssued = 0;
            long virtualSoldOut = 0;
            for (Long userId : users) {                    // 줄 순서 그대로
                if (userId >= 0) {
                    queue.saveResult(eventId, userId, issueReal(eventId, userId));
                    continue;
                }
                // 시연 러시 가상 사용자 (회원이 아니라 Redis에서만 판정)
                if (!soldOut && stockRepository.tryIssue(eventId, userId) == CouponStockRedisRepository.SUCCESS) {
                    virtualIssued++;
                } else {
                    virtualSoldOut++;
                    soldOut = true;                        // 재고는 줄기만 하므로 한 번 마감이면 계속 마감
                }
            }
            recordDemo(eventId, virtualIssued, virtualSoldOut);
        }
    }

    // 진짜 사용자 = 기존 쿠폰 받기 그대로 (Redis Lua → 성공만 DB 저장)
    private String issueReal(Long eventId, Long userId) {
        try {
            couponIssueService.issue(userId, eventId);
            return ISSUED;
        } catch (BusinessException e) {
            return e.getErrorCode().name();                    // COUPON_SOLD_OUT, COUPON_ALREADY_ISSUED …
        } catch (RuntimeException e) {
            log.warn("[coupon-queue] 발급 실패 eventId={} userId={} : {}", eventId, userId, e.getMessage());
            return "COUPON_ISSUE_FAILED";
        }
    }

    // 시연 러시 집계(demo:rush:{eventId})가 있으면 가상 사용자 숫자만 올림
    private void recordDemo(Long eventId, long issued, long soldOut) {
        if (issued + soldOut == 0) {
            return;
        }
        String key = "demo:rush:" + eventId;
        if (Boolean.TRUE.equals(redis.hasKey(key))) {
            redis.opsForHash().increment(key, "issued", issued);
            redis.opsForHash().increment(key, "soldOut", soldOut);
            redis.opsForHash().increment(key, "processed", issued + soldOut);
        }
    }

    private static String message(String result) {
        if (ISSUED.equals(result)) {
            return "쿠폰을 받았어요! 주문할 때 바로 쓸 수 있어요.";
        }
        try {
            return CouponErrorCode.valueOf(result).getMessage();
        } catch (IllegalArgumentException e) {
            return "쿠폰을 받지 못했어요. 잠시 후 다시 시도해 주세요.";
        }
    }
}