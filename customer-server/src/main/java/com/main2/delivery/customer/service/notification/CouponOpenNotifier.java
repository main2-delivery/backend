package com.main2.delivery.customer.service.notification;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.CouponEventEntity;
import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.customer.repository.coupon.CouponEventRepository;
import com.main2.delivery.customer.repository.coupon.CouponNotifyRedisRepository;
import com.main2.delivery.customer.repository.notification.PushSettingRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 선착순 쿠폰 오픈 알림 (알림 신청한 사람에게만, DUDU-41)
// 1분마다 "10분 안에 시작" → BEFORE, "방금(1분 안에) 시작" → OPEN 알림을 단계마다 한 번씩
// 한 번만: Redis SETNX(coupon:{id}:notified:{phase}) → 서버가 여러 대여도 한 서버만 보냄
// 신청 후 혜택 동의를 끈 사람은 제외. 야간·"(광고)" 표시는 PushService(공통 발송)가 처리
@Slf4j
@Component
@RequiredArgsConstructor
public class CouponOpenNotifier {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");   // 쿠폰 시각은 한국 시간으로 저장됨
    private static final int BEFORE_MINUTES = 10;                   // 오픈 몇 분 전에 미리 알릴지
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final CouponEventRepository couponEventRepository;
    private final CouponNotifyRedisRepository notifyRepository;
    private final PushSettingRepository pushSettingRepository;
    private final NotificationService notificationService;
    private final PushService pushService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 25_000)
    public void notifyOpening() {
        LocalDateTime now = LocalDateTime.now(SEOUL);
        // 방금(1분 안에) 열렸거나 10분 안에 열리는 쿠폰
        List<CouponEventEntity> events = couponEventRepository.findByStartsAtBetween(
                now.minusMinutes(1), now.plusMinutes(BEFORE_MINUTES));
        for (CouponEventEntity event : events) {
            try {
                notifyOne(event, now);
            } catch (Exception e) {
                log.warn("쿠폰 오픈 알림 실패 eventId={}", event.getId(), e);
            }
        }
    }

    // 쿠폰 하나: 아직 안 열렸으면 BEFORE, 열렸으면 OPEN 단계로 한 번만
    private void notifyOne(CouponEventEntity event, LocalDateTime now) {
        boolean upcoming = event.getStartsAt().isAfter(now);
        String phase = upcoming ? "before" : "open";
        if (!notifyRepository.markNotified(event.getId(), phase)) {
            return;   // 이 단계는 이미 보냄
        }

        List<Long> userIds = targets(event.getId());
        if (userIds.isEmpty()) {
            return;
        }

        String title = upcoming
                ? "선착순 쿠폰이 " + event.getStartsAt().format(HHMM) + "에 열려요"
                : "선착순 쿠폰이 열렸어요";
        String body = event.getName() + " · " + event.getDiscountAmount() + "원 할인, 선착순 마감";

        // 알림센터 저장(단계마다 따로) → 저장된 사람에게만 푸시
        List<Long> saved = notificationService.saveForUsers(NotificationType.COUPON, event.getId(), userIds,
                "COUPON:" + event.getId() + ":" + phase, title, body);
        pushService.send(NotificationType.COUPON, event.getId(), saved, title, body);
        log.info("쿠폰 오픈 알림 eventId={} 단계={} 신청자={}명 저장={}명", event.getId(), phase, userIds.size(), saved.size());
    }

    // 알림 신청자 중 지금도 혜택 알림에 동의한 사람
    private List<Long> targets(Long eventId) {
        Set<String> subscribers = notifyRepository.subscribers(eventId);
        if (subscribers.isEmpty()) {
            return List.of();
        }
        Set<Long> marketing = new HashSet<>(pushSettingRepository.findMarketingUserIds());
        return subscribers.stream()
                .map(Long::valueOf)
                .filter(marketing::contains)
                .toList();
    }
}