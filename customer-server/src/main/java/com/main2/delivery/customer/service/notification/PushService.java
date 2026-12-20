package com.main2.delivery.customer.service.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.core.entity.UserDeviceEntity;
import com.main2.delivery.customer.repository.notification.PushSetting;
import com.main2.delivery.customer.repository.notification.PushSettingRepository;
import com.main2.delivery.customer.repository.notification.UserDeviceRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 푸시 공통 발송
// send(): 수신 설정·야간 규칙으로 거른 뒤 → 기기 토큰 모으기 → 묶음 발송은 PushDispatcher에 맡김
// 부르는 쪽(TimeDealOpenNotifier, ReviewRequestScheduler, OrderEventHandler)은 바뀌는 것 없음
@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {

    private final UserDeviceRepository userDeviceRepository;
    private final PushSettingRepository pushSettingRepository;
    private final PushPolicy pushPolicy;
    private final PushSender pushSender;          // 보낼 수 있는 상태인지 확인용 (실제 객체는 FcmPushSender)
    private final PushDispatcher pushDispatcher;  // 묶음으로 나눠 보내는 일 담당

    // 주문 알림 한 명 (기존 호출부 OrderEventHandler 그대로 쓰려고 남겨 둠)
    public void sendToUser(Long userId, String title, String body, Long orderId) {
        List<Long> userIds = new ArrayList<>();
        userIds.add(userId);
        send(NotificationType.ORDER, orderId, userIds, title, body);
    }

    // [공통 발송] 종류·대상 번호·받을 사람들 → 규칙을 통과한 사람의 기기에만 푸시
    // 알림센터 저장은 여기서 하지 않음 (NotificationService에서 따로)
    public void send(NotificationType type, Long targetId, List<Long> userIds, String title, String body) {
        if (!pushSender.isEnabled() || userIds == null || userIds.isEmpty()) {
            return;
        }

        // [1] 수신 설정으로 거름 (설정 줄이 없으면 기본값: 서비스 켜짐, 혜택 꺼짐)
        Map<Long, PushSetting> settings = pushSettingRepository.findByUserIds(userIds);
        List<Long> allowed = new ArrayList<>();
        for (Long userId : userIds) {
            PushSetting setting = settings.getOrDefault(userId, PushSetting.defaults());
            if (pushPolicy.canPush(type, setting)) {
                allowed.add(userId);
            }
        }
        if (allowed.isEmpty()) {
            log.info("푸시 대상 없음 type={} targetId={} 요청={}명", type, targetId, userIds.size());
            return;
        }

        // [2] 보낼 수 있는 사람들의 기기 토큰
        List<UserDeviceEntity> devices = userDeviceRepository.findByUserIdIn(allowed);
        List<String> tokens = new ArrayList<>();
        for (UserDeviceEntity device : devices) {
            tokens.add(device.getFcmToken());   // 엔티티가 아니라 문자열(토큰)만 뽑아서 넘김 → 2차 스레드풀에서 중요
        }
        if (tokens.isEmpty()) {
            return;
        }

        // [3] 광고성이면 "(광고)"·수신거부 안내를 붙여서 보낼 내용 하나로 묶음
        PushMessage message = new PushMessage(type, targetId,
                pushPolicy.title(type, title), pushPolicy.body(type, body));

        // [4] 500개씩 나눠서 발송 (+ 걸린 시간 측정)
        // System.nanoTime() = 시간 차이를 재기 위한 숫자 (나노초 = 10억분의 1초). 시계 시간이 아님
        long start = System.nanoTime();
        PushResult result = pushDispatcher.dispatch(message, tokens);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;   // 나노초 → 밀리초 (1_000_000은 숫자 1000000을 읽기 쉽게 쓴 것)

        // [5] 다시는 못 받는 기기 정리 (전에는 sendChunk 안에서 바로 지웠음, 4차에서 한 번에 지우게 바꿈)
        for (String token : result.expiredTokens()) {
            userDeviceRepository.deleteByFcmToken(token);
        }

        log.info("푸시 발송 type={} targetId={} 대상={}명 기기={}대 성공={} 실패={} 걸린시간={}ms",
                type, targetId, allowed.size(), tokens.size(), result.success(), result.failure(), elapsedMs);
    }
}