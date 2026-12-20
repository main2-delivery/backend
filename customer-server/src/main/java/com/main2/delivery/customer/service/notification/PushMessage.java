package com.main2.delivery.customer.service.notification;

import com.main2.delivery.core.entity.NotificationType;

// 보낼 푸시 내용 하나를 담는 record
// record = 값만 담는 클래스를 짧게 쓰는 문법 (Java 16부터)
// 괄호 안에 적은 4개가 자동으로 private final 필드가 됨
// 생성자, 값 꺼내는 메서드(type(), targetId() ...), equals, hashCode, toString도 자동으로 만들어짐
// final이라 한 번 만들면 값을 못 바꿈 (불변 객체)
// → 2차에서 여러 스레드가 이 객체를 같이 읽어도 누가 바꿀 수 없으니까 안전함
public record PushMessage(
        NotificationType type,   // 알림 종류 (ORDER, REVIEW, COUPON, TIMEDEAL)
        Long targetId,           // 눌렀을 때 이동할 대상 번호 (주문 번호, 타임딜 번호 ...)
        String title,            // 푸시 제목 ("(광고)"가 이미 붙은 상태)
        String body              // 푸시 내용 (수신거부 안내가 이미 붙은 상태)
) {
}