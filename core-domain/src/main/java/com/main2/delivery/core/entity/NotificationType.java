package com.main2.delivery.core.entity;

// 알림 종류 (푸시 data의 type, 알림센터 type 컬럼)
// ORDER·REVIEW는 서비스 알림, COUPON·TIMEDEAL은 혜택(광고성) 알림
public enum NotificationType {
    ORDER,      // 주문·배달현황 (targetId = 주문 번호)
    REVIEW,     // 배달 완료 30분 뒤 리뷰 요청 (targetId = 주문 번호)
    COUPON,     // 선착순 쿠폰 오픈 (targetId = 쿠폰 이벤트 번호)
    TIMEDEAL,   // 타임딜 오픈 (targetId = 타임딜 번호)
    CHAT;       // 채팅 상담 종료 예고 (푸시만, 알림센터에는 저장 안 함. targetId = 0)

    // 광고성 알림인지 (혜택 동의·야간 동의·"(광고)" 표시 대상)
    public boolean isMarketing() {
        return this == COUPON || this == TIMEDEAL;
    }
}
