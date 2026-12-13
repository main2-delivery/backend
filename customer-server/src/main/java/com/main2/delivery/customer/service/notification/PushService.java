package com.main2.delivery.customer.service.notification;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.main2.delivery.core.entity.UserDeviceEntity;
import com.main2.delivery.customer.repository.notification.UserDeviceRepository;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// FCM 푸시 발송 (키 파일이 없으면 푸시만 끄고 나머지 기능은 그대로)
@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {

    // 앱(MainActivity)에서 만든 중요도 높은 알림 채널 이름과 같아야 함
    private static final String ORDER_CHANNEL_ID = "ddip_order";

    private final UserDeviceRepository userDeviceRepository;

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

    // 고객의 기기 전부에 푸시 (기기가 없거나 푸시가 꺼져 있으면 아무것도 안 함)
    public void sendToUser(Long userId, String title, String body, Long orderId) {
        if (messaging == null) {
            return;
        }
        List<UserDeviceEntity> devices = userDeviceRepository.findByUserId(userId);
        for (UserDeviceEntity device : devices) {
            Message message = Message.builder()
                    .setToken(device.getFcmToken())
                    .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                    .putData("orderId", String.valueOf(orderId))   // 앱에서 누르면 이 주문 추적 화면으로
                    // 안드로이드: 높은 우선순위(잠금·절전 상태에서도 바로 전달) + 중요도 높은 채널(화면 위 팝업)
                    .setAndroidConfig(AndroidConfig.builder()
                            .setPriority(AndroidConfig.Priority.HIGH)
                            .setNotification(AndroidNotification.builder()
                                    .setChannelId(ORDER_CHANNEL_ID)
                                    .setPriority(AndroidNotification.Priority.HIGH)
                                    .build())
                            .build())
                    .build();
            try {
                messaging.send(message);
            } catch (FirebaseMessagingException e) {
                // 앱 삭제·토큰 만료처럼 더 이상 못 받는 기기는 지움
                MessagingErrorCode code = e.getMessagingErrorCode();
                if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                    userDeviceRepository.delete(device);
                }
                log.warn("푸시 실패 deviceId={} code={}", device.getId(), code);
            }
        }
    }
}