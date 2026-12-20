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

// PushSender 약속을 진짜 FCM으로 구현한 클래스
// implements PushSender = "PushSender의 메서드를 전부 내가 채우겠다"
// @Component = 스프링이 서버 켤 때 이 객체를 하나 만들어서 관리함 (빈)
// PushSender 타입을 달라는 곳이 있으면 스프링이 이 객체를 넣어 줌 (PushSender 구현 빈이 이것 하나뿐이라서)
@Slf4j
@Component
public class FcmPushSender implements PushSender {

    // 앱(MainActivity)에서 만든 중요도 높은 알림 채널 이름과 같아야 함
    private static final String ORDER_CHANNEL_ID = "ddip_order";

    // application.yml의 ddip.firebase.credentials-path 값을 넣어 줌
    @Value("${ddip.firebase.credentials-path}")
    private String credentialsPath;

    // Firebase 발송 객체. null이면 푸시 꺼짐 (키 파일이 없을 때)
    private FirebaseMessaging messaging;

    // @PostConstruct = 스프링이 이 객체를 만들고 값(@Value)까지 다 넣은 직후에 한 번 실행
    @PostConstruct
    public void init() {
        File file = new File(credentialsPath);
        if (!file.exists()) {
            log.warn("Firebase 키 파일이 없어 푸시를 보내지 않음 path={}", file.getAbsolutePath());
            return;
        }
        // try-with-resources: 괄호 안에서 연 파일을 블록이 끝나면 자동으로 닫음 (close 안 써도 됨)
        try (FileInputStream in = new FileInputStream(file)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(in))
                    .build();
            // 이미 연결된 Firebase가 있으면 그걸 쓰고, 없으면 새로 연결
            FirebaseApp app = FirebaseApp.getApps().isEmpty()
                    ? FirebaseApp.initializeApp(options)
                    : FirebaseApp.getInstance();
            messaging = FirebaseMessaging.getInstance(app);
            log.info("Firebase 푸시 사용 준비 완료");
        } catch (IOException e) {
            // IOException = 파일 읽기 실패 (checked 예외라 반드시 잡거나 throws 해야 함)
            log.warn("Firebase 키 파일을 읽지 못해 푸시를 보내지 않음", e);
        }
    }

    // @Override = 인터페이스(부모)의 메서드를 내가 채운다는 표시. 이름·매개변수가 틀리면 컴파일 에러로 알려 줌
    @Override
    public boolean isEnabled() {
        return messaging != null;
    }

    @Override
    public PushResult sendChunk(PushMessage message, List<String> tokens) {
        // 보낼 메시지 만들기 (기존 코드 그대로)
        MulticastMessage.Builder builder = MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder()
                        .setTitle(message.title())      // record는 getTitle()이 아니라 title()로 꺼냄
                        .setBody(message.body())
                        .build())
                .putData("type", message.type().name())                   // 앱이 이걸 보고 이동할 화면을 고름
                .putData("targetId", String.valueOf(message.targetId()))
                // 안드로이드: 높은 우선순위 + 중요도 높은 채널 (잠금·절전 상태에서도 바로 팝업)
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(ORDER_CHANNEL_ID)
                                .setPriority(AndroidNotification.Priority.HIGH)
                                .build())
                        .build());
        // 예전 앱 호환: 주문 알림은 orderId도 같이 넣음
        if (message.type() == NotificationType.ORDER) {
            builder.putData("orderId", String.valueOf(message.targetId()));
        }

        try {
            // FCM에 묶음을 보내고 응답이 올 때까지 기다림 (이 시간이 2차에서 줄이려는 대기 시간)
            BatchResponse response = messaging.sendEachForMulticast(builder.build());

            // 실패한 기기 중 "다시는 못 받는 기기"만 골라 담음
            List<String> expiredTokens = new ArrayList<>();
            List<SendResponse> results = response.getResponses();   // 응답 순서 = 보낸 토큰 순서
            for (int i = 0; i < results.size(); i++) {
                SendResponse result = results.get(i);
                if (result.isSuccessful()) {
                    continue;
                }
                MessagingErrorCode code = result.getException().getMessagingErrorCode();
                // 앱 삭제·토큰 만료 → 지울 대상 (여기서 지우지 않고 결과로 넘김)
                if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                    expiredTokens.add(tokens.get(i));
                }
                log.warn("푸시 실패 type={} code={}", message.type(), code);
            }
            return new PushResult(response.getSuccessCount(), response.getFailureCount(), expiredTokens);

        } catch (FirebaseMessagingException e) {
            // 묶음 전체가 실패 (네트워크 오류 등) → 전부 실패로 기록
            log.warn("푸시 묶음 발송 실패 type={} 기기={}대", message.type(), tokens.size(), e);
            return new PushResult(0, tokens.size(), new ArrayList<>());
        }
    }
}