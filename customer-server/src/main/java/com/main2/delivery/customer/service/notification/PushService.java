package com.main2.delivery.customer.service.notification;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import com.main2.delivery.core.entity.NotificationType;
import com.main2.delivery.core.entity.UserDeviceEntity;
import com.main2.delivery.customer.repository.notification.PushSetting;
import com.main2.delivery.customer.repository.notification.PushSettingRepository;
import com.main2.delivery.customer.repository.notification.UserDeviceRepository;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// FCM 푸시 발송 (키 파일이 없으면 푸시만 끄고 나머지 기능은 그대로)
// 공통 발송 send(): 수신 설정·야간 규칙으로 거른 뒤 여러 기기에 한 번에(multicast) 보냄
@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {

    // 앱(MainActivity)에서 만든 중요도 높은 알림 채널 이름과 같아야 함
    private static final String ORDER_CHANNEL_ID = "ddip_order";
    // FCM multicast 한 번에 보낼 수 있는 최대 기기 수
    private static final int MULTICAST_LIMIT = 500;

    private final UserDeviceRepository userDeviceRepository;
    private final PushSettingRepository pushSettingRepository;
    private final PushPolicy pushPolicy;

    @Value("${ddip.firebase.credentials-path}")
    private String credentialsPath;

    private FirebaseMessaging messaging;   // null이면 푸시 꺼짐

    // 서버가 켜질 때 한 번: 키 파일로 Firebase 연결
    @PostConstruct
    public void init() {
        File file = new File(credentialsPath);
        if (!file.exists()) {
            log.warn("Firebase 키 파일이 없어 푸시를 보내지 않음 path={}", file.getAbsolutePath());
            return;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(in))
                    .build();
            FirebaseApp app = FirebaseApp.getApps().isEmpty()
                    ? FirebaseApp.initializeApp(options)
                    : FirebaseApp.getInstance();
            messaging = FirebaseMessaging.getInstance(app);
            log.info("Firebase 푸시 사용 준비 완료");
        } catch (IOException e) {
            log.warn("Firebase 키 파일을 읽지 못해 푸시를 보내지 않음", e);
        }
    }

    // 주문 알림 한 명 (기존 호출부 OrderEventHandler 그대로 쓰려고 남겨 둠)
    public void sendToUser(Long userId, String title, String body, Long orderId) {
        List<Long> userIds = new ArrayList<>();
        userIds.add(userId);
        send(NotificationType.ORDER, orderId, userIds, title, body);
    }

    // [공통 발송] 종류·대상 번호·받을 사람들 → 규칙을 통과한 사람의 기기에만 푸시
    // 알림센터 저장은 여기서 하지 않음 (NotificationService에서 따로)
    public void send(NotificationType type, Long targetId, List<Long> userIds, String title, String body) {
        if (messaging == null || userIds == null || userIds.isEmpty()) {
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
            tokens.add(device.getFcmToken());
        }
        if (tokens.isEmpty()) {
            return;
        }

        // [3] 광고성이면 "(광고)"·수신거부 안내를 붙임
        String pushTitle = pushPolicy.title(type, title);
        String pushBody = pushPolicy.body(type, body);

        // [4] 500개씩 나눠서 multicast
        int success = 0;
        for (int from = 0; from < tokens.size(); from += MULTICAST_LIMIT) {
            int to = Math.min(from + MULTICAST_LIMIT, tokens.size());
            List<String> chunk = tokens.subList(from, to);
            success += sendChunk(type, targetId, chunk, pushTitle, pushBody);
        }
        log.info("푸시 발송 type={} targetId={} 대상={}명 기기={}대 성공={}",
                type, targetId, allowed.size(), tokens.size(), success);
    }

    // 기기 묶음 하나 보내기 → 성공 개수
    private int sendChunk(NotificationType type, Long targetId, List<String> tokens, String title, String body) {
        MulticastMessage.Builder builder = MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .putData("type", type.name())                         // 앱이 이걸 보고 이동할 화면을 고름
                .putData("targetId", String.valueOf(targetId))
                // 안드로이드: 높은 우선순위(잠금·절전 상태에서도 바로 전달) + 중요도 높은 채널(화면 위 팝업)
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(ORDER_CHANNEL_ID)
                                .setPriority(AndroidNotification.Priority.HIGH)
                                .build())
                        .build());
        // 예전 앱 호환: 주문 알림은 orderId도 같이 넣음
        if (type == NotificationType.ORDER) {
            builder.putData("orderId", String.valueOf(targetId));
        }

        try {
            BatchResponse response = messaging.sendEachForMulticast(builder.build());
            List<SendResponse> results = response.getResponses();
            for (int i = 0; i < results.size(); i++) {
                SendResponse result = results.get(i);
                if (result.isSuccessful()) {
                    continue;
                }
                // 앱 삭제·토큰 만료처럼 더 이상 못 받는 기기는 지움
                MessagingErrorCode code = result.getException().getMessagingErrorCode();
                if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                    userDeviceRepository.deleteByFcmToken(tokens.get(i));
                }
                log.warn("푸시 실패 type={} code={}", type, code);
            }
            return response.getSuccessCount();
        } catch (FirebaseMessagingException e) {
            log.warn("푸시 묶음 발송 실패 type={} 기기={}대", type, tokens.size(), e);
            return 0;
        }
    }
}
