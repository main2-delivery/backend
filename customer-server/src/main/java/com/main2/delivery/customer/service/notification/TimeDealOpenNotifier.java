package com.main2.delivery.customer.service.notification;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.core.entity.TimeDealEntity;
import com.main2.delivery.customer.repository.notification.PushSettingRepository;
import com.main2.delivery.customer.repository.timedeal.TimeDealRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 타임딜 오픈 알림 (혜택 알림 동의자 전체, DUDU-113 후속)
// 1분마다 "5분 안에 시작하는(또는 방금 시작한)" 타임딜을 찾아서 한 번만 보냄
// 한 번만: Redis SETNX(timedeal:{id}:open-notified) → 서버가 여러 대여도 한 서버만 보냄
// 야간(21~08시)은 PushPolicy가 야간 동의한 사람에게만 푸시
@Slf4j
@Component
@RequiredArgsConstructor
public class TimeDealOpenNotifier {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");   // 타임딜 시각은 한국 시간으로 저장됨
    private static final int BEFORE_MINUTES = 5;                    // 시작 몇 분 전에 보낼지
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final TimeDealRepository timeDealRepository;
    private final PushSettingRepository pushSettingRepository;
    private final NotificationService notificationService;
    private final PushService pushService;
    private final StringRedisTemplate redis;

    @Scheduled(fixedDelay = 60_000, initialDelay = 20_000)
    public void notifyOpening() {
        LocalDateTime now = LocalDateTime.now(SEOUL);
        // 방금(1분 안에) 시작했거나 5분 안에 시작하는 타임딜 (시연처럼 "지금 시작"으로 만들어도 걸리게)
        List<TimeDealEntity> deals = timeDealRepository.findByStartsAtBetween(
                now.minusMinutes(1), now.plusMinutes(BEFORE_MINUTES));
        for (TimeDealEntity deal : deals) {
            try {
                notifyOne(deal, now);
            } catch (Exception e) {
                log.warn("타임딜 오픈 알림 실패 dealId={}", deal.getId(), e);
            }
        }
    }

    // 타임딜 하나: 처음 잡은 서버만 → 동의자에게 알림센터 저장 + 푸시
    private void notifyOne(TimeDealEntity deal, LocalDateTime now) {
        String key = "timedeal:" + deal.getId() + ":open-notified";
        Boolean first = redis.opsForValue().setIfAbsent(key, "1", Duration.ofDays(1));
        if (!Boolean.TRUE.equals(first)) {
            return;   // 이미 보냄
        }

        List<Long> userIds = pushSettingRepository.findMarketingUserIds();
        if (userIds.isEmpty()) {
            return;
        }

        String title = deal.getStartsAt().isAfter(now) ? "타임딜이 곧 열려요" : "타임딜이 열렸어요";
        String body = deal.getBrandKeyword() + " " + deal.getMenuKeyword() + " " + deal.getDiscountPercent()
                + "% · " + deal.getStartsAt().format(HHMM) + " 시작, 선착순 마감";

        // 알림센터는 동의자에게만 저장, 푸시는 그중 야간 규칙까지 통과한 사람에게만
        List<Long> saved = notificationService.saveForUsers(NotificationType.TIMEDEAL, deal.getId(), userIds,
                "TIMEDEAL:" + deal.getId(), title, body);
        pushService.send(NotificationType.TIMEDEAL, deal.getId(), saved, title, body);
        log.info("타임딜 오픈 알림 dealId={} 동의자={}명 저장={}명", deal.getId(), userIds.size(), saved.size());
    }
}
