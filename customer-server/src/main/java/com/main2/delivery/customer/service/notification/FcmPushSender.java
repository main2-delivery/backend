package com.main2.delivery.customer.service.notification;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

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

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

// 진짜 FCM으로 보내는 클래스
@Slf4j
@Component
public class FcmPushSender implements PushSender {

    private static final String ORDER_CHANNEL_ID = "ddip_order";

    @Value("${ddip.firebase.credentials-path}")
    private String credentialsPath;

    private FirebaseMessaging messaging;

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

    @Override
    public boolean isEnabled() {
        return messaging != null;
    }

    @Override
    public PushResult sendChunk(PushMessage message, List<String> tokens) {
        MulticastMessage.Builder builder = MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder()
                        .setTitle(message.title())
                        .setBody(message.body())
                        .build())
                .putData("type", message.type().name())
                .putData("targetId", String.valueOf(message.targetId()))
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(ORDER_CHANNEL_ID)
                                .setPriority(AndroidNotification.Priority.HIGH)
                                .build())
                        .build());
        if (message.type() == NotificationType.ORDER) {
            builder.putData("orderId", String.valueOf(message.targetId()));
        }

        try {
            BatchResponse response = messaging.sendEachForMulticast(builder.build());

            List<String> expiredTokens = new ArrayList<>();   // 영영 실패 → DB에서 지울 기기
            List<String> retryTokens = new ArrayList<>();     // 잠깐 실패 → 다시 보내 볼 기기
            List<SendResponse> results = response.getResponses();
            for (int i = 0; i < results.size(); i++) {
                SendResponse result = results.get(i);
                if (result.isSuccessful()) {
                    continue;
                }
                MessagingErrorCode code = result.getException().getMessagingErrorCode();
                if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                    // 앱 삭제·토큰 만료 → 다시 보내도 소용없음
                    expiredTokens.add(tokens.get(i));
                } else if (code == MessagingErrorCode.UNAVAILABLE
                        || code == MessagingErrorCode.INTERNAL
                        || code == MessagingErrorCode.QUOTA_EXCEEDED) {
                    // Firebase가 잠깐 바쁨·오류·너무 많이 보냄 → 조금 뒤에 다시 보내면 될 수 있음
                    retryTokens.add(tokens.get(i));
                }
                log.warn("푸시 실패 type={} code={}", message.type(), code);
            }
            return new PushResult(response.getSuccessCount(), response.getFailureCount(), expiredTokens, retryTokens);

        } catch (FirebaseMessagingException e) {
            // 묶음 통째로 실패 (네트워크 끊김 등) → 묶음 전체를 다시 보내 볼 대상으로
            log.warn("푸시 묶음 발송 실패 type={} 기기={}대", message.type(), tokens.size(), e);
            return new PushResult(0, tokens.size(), new ArrayList<>(), new ArrayList<>(tokens));
        }
    }
}