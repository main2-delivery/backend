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

@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {

    private final UserDeviceRepository userDeviceRepository;
    private final PushSettingRepository pushSettingRepository;
    private final PushPolicy pushPolicy;
    private final PushSender pushSender;
    private final PushDispatcher pushDispatcher;

    public void sendToUser(Long userId, String title, String body, Long orderId) {
        List<Long> userIds = new ArrayList<>();
        userIds.add(userId);
        send(NotificationType.ORDER, orderId, userIds, title, body);
    }

    public void send(NotificationType type, Long targetId, List<Long> userIds, String title, String body) {
        if (!pushSender.isEnabled() || userIds == null || userIds.isEmpty()) {
            return;
        }

        // [1] 수신 설정으로 거름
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

        // [2] 기기 토큰
        List<UserDeviceEntity> devices = userDeviceRepository.findByUserIdIn(allowed);
        List<String> tokens = new ArrayList<>();
        for (UserDeviceEntity device : devices) {
            tokens.add(device.getFcmToken());
        }
        if (tokens.isEmpty()) {
            return;
        }

        // [3] 보낼 내용
        PushMessage message = new PushMessage(type, targetId,
                pushPolicy.title(type, title), pushPolicy.body(type, body));

        // [4] 발송 (스레드풀 + 재시도는 PushDispatcher 안에서)
        long start = System.nanoTime();
        PushResult result = pushDispatcher.dispatch(message, tokens);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        // [5] 못 받는 기기를 DELETE 한 번으로 정리 (전: 1대마다 DELETE 1번)
        if (!result.expiredTokens().isEmpty()) {
            int deleted = userDeviceRepository.deleteTokens(result.expiredTokens());
            log.info("못 받는 기기 {}대 정리", deleted);
        }

        log.info("푸시 발송 type={} targetId={} 대상={}명 기기={}대 성공={} 실패={} 재시도후실패={} 걸린시간={}ms",
                type, targetId, allowed.size(), tokens.size(),
                result.success(), result.failure(), result.retryTokens().size(), elapsedMs);
    }
}