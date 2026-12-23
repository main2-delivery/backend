package com.main2.delivery.customer.service.notification;

import java.time.LocalTime;
import java.time.ZoneId;

import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.customer.repository.notification.PushSetting;

// 알림 종류별 "지금 이 사람에게 푸시를 보내도 되는지" 규칙 (현우와 합의, 2026-12-17)
// - ORDER: 주문 알림 켜짐이면 24시간 보냄
// - REVIEW: 리뷰 알림 켜짐 + 08~21시만 (밤이면 안 보냄, 다음 날로 미루지 않음)
// - COUPON·TIMEDEAL(광고성): 혜택 동의 필수, 21~08시는 야간 동의도 있어야 보냄
// 푸시만 막는 규칙이고 알림센터 저장은 따로 판단함
@Component
public class PushPolicy {

    // 서버 시간대와 상관없이 한국 시간으로 판단 (EC2가 UTC여도 어긋나지 않게)
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int NIGHT_START_HOUR = 21;   // 21:00부터
    private static final int NIGHT_END_HOUR = 8;      // 08:00 전까지

    // 지금 보내도 되는지
    public boolean canPush(NotificationType type, PushSetting setting) {
        return canPush(type, setting, LocalTime.now(SEOUL));
    }

    // 시각을 받아서 판단 (테스트에서 시각을 바꿔 확인할 수 있게)
    public boolean canPush(NotificationType type, PushSetting setting, LocalTime now) {
        boolean night = isNight(now);
        switch (type) {
            case ORDER:
                return setting.orderPush();
            case CHAT:   // 상담 중 종료 예고 = 서비스 알림이라 주문 알림 설정을 따름 (24시간)
                return setting.orderPush();
            case REVIEW:
                return setting.reviewPush() && !night;
            case COUPON:
            case TIMEDEAL:
                if (!setting.marketingPush()) {
                    return false;
                }
                if (night) {
                    return setting.nightPush();
                }
                return true;
            default:
                return false;
        }
    }

    // 야간(21:00 ~ 다음 날 08:00)인지
    public boolean isNight(LocalTime now) {
        int hour = now.getHour();
        return hour >= NIGHT_START_HOUR || hour < NIGHT_END_HOUR;
    }

    // 푸시 제목: 광고성은 앞에 "(광고)"
    public String title(NotificationType type, String title) {
        if (type.isMarketing()) {
            return "(광고) " + title;
        }
        return title;
    }

    // 푸시 내용: 광고성은 끝에 수신 거부 방법 안내
    public String body(NotificationType type, String body) {
        if (type.isMarketing()) {
            return body + "\n수신거부: 마이 > 설정";
        }
        return body;
    }
}
