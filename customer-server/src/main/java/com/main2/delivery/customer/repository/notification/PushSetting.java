package com.main2.delivery.customer.repository.notification;

// 고객 한 명의 알림 수신 설정 (현우 V17 user 테이블 컬럼)
// orderPush: 주문·배달현황 / reviewPush: 리뷰 요청 / marketingPush: 혜택(광고성) / nightPush: 야간 혜택
public record PushSetting(boolean orderPush, boolean reviewPush, boolean marketingPush, boolean nightPush) {

    // 설정 줄을 못 찾았을 때 (컬럼 기본값과 같게: 서비스 알림 켜짐, 혜택 꺼짐)
    public static PushSetting defaults() {
        return new PushSetting(true, true, false, false);
    }
}
