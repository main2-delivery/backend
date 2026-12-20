package com.main2.delivery.customer.service.notification;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.ErrorCode;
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

            List<String> expiredTokens = new ArrayList<>();
            List<String> retryTokens = new ArrayList<>();
            int otherFailures = 0;                       // 영영도 잠깐도 아닌 실패 (기록만)
            List<SendResponse> results = response.getResponses();
            for (int i = 0; i < results.size(); i++) {
                SendResponse result = results.get(i);
                if (result.isSuccessful()) {
                    continue;
                }
                FirebaseMessagingException error = result.getException();
                if (isExpired(error)) {
                    expiredTokens.add(tokens.get(i));
                } else if (isRetryable(error)) {
                    retryTokens.add(tokens.get(i));
                } else {
                    otherFailures++;
                }
            }
            // 폰 1대마다 로그를 찍으면 1만 대 실패 시 1만 줄 → 묶음마다 한 줄로 요약
            if (response.getFailureCount() > 0) {
                log.warn("푸시 실패 type={} 실패={}대 (못받는폰={}, 잠깐실패={}, 기타={})",
                        message.type(), response.getFailureCount(),
                        expiredTokens.size(), retryTokens.size(), otherFailures);
            }
            return new PushResult(response.getSuccessCount(), response.getFailureCount(), expiredTokens, retryTokens);

        } catch (FirebaseMessagingException e) {
            log.warn("푸시 묶음 발송 실패 type={} 기기={}대", message.type(), tokens.size(), e);
            return new PushResult(0, tokens.size(), new ArrayList<>(), new ArrayList<>(tokens));
        }
    }

    // 다시 보내도 소용없는 실패인가 (앱 삭제·잘못된 토큰) → DB에서 지울 대상
    // 이유1(MessagingErrorCode)이 비어 있으면(null) HTTP 상태로 채워지는 이유2(ErrorCode)를 대신 봄
    //   (실측: 라이브러리가 에러 내용을 읽다 "Not in GZIP format"이 나서 이유1이 null로 옴)
    //   이유1 UNREGISTERED = HTTP 404 = 이유2 NOT_FOUND
    //   이유1 INVALID_ARGUMENT = HTTP 400 = 이유2 INVALID_ARGUMENT
    private boolean isExpired(FirebaseMessagingException error) {
        MessagingErrorCode code = error.getMessagingErrorCode();
        if (code != null) {
            return code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT;
        }
        ErrorCode fallback = error.getErrorCode();
        return fallback == ErrorCode.NOT_FOUND || fallback == ErrorCode.INVALID_ARGUMENT;
    }

    // 조금 뒤에 다시 보내면 될 수 있는 실패인가 (Firebase 바쁨·잠깐 오류·너무 많이 보냄)
    //   이유1 QUOTA_EXCEEDED = HTTP 429 = 이유2 RESOURCE_EXHAUSTED
    private boolean isRetryable(FirebaseMessagingException error) {
        MessagingErrorCode code = error.getMessagingErrorCode();
        if (code != null) {
            return code == MessagingErrorCode.UNAVAILABLE
                    || code == MessagingErrorCode.INTERNAL
                    || code == MessagingErrorCode.QUOTA_EXCEEDED;
        }
        ErrorCode fallback = error.getErrorCode();
        return fallback == ErrorCode.UNAVAILABLE
                || fallback == ErrorCode.INTERNAL
                || fallback == ErrorCode.RESOURCE_EXHAUSTED;
    }
}