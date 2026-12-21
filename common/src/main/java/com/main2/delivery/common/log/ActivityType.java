package com.main2.delivery.common.log;

// 고객 행동 종류 (#69). 이탈 예측·자주 가는 가게 분석용
public enum ActivityType {
    NONE,                        // 남기지 않음 (성공 또는 실패 한쪽만 남길 때)

    // 둘러보기
    APP_OPEN,                    // 앱 진입 (/me)
    STORE_LIST_VIEW,             // 가게 목록·카테고리
    STORE_VIEW,                  // 가게 상세
    REVIEW_LIST_VIEW,            // 리뷰 목록
    SEARCH,                      // 검색

    // 구매
    CART_ADD,
    CART_CLEAR,
    ORDER_CREATE,
    ORDER_CANCEL,
    REORDER,                     // 주문 내역에서 다시 담기
    REVIEW_WRITE,
    FAVORITE_ADD,
    FAVORITE_REMOVE,
    COUPON_ISSUE,                // 쿠폰 받기

    // 불만 신호
    TRACKING_VIEW,               // 주문 추적 화면 (한 주문에 여러 번 = 늦어서 불안)
    ORDER_REJECTED,              // 업주가 거절 (MQ 이벤트)

    // 이탈 신호
    PAYMENT_FAIL,
    REFUND_REQUEST,
    ADDRESS_UPDATE,
    ADDRESS_DELETE,
    NOTIFICATION_SETTING_CHANGE  // 알림 끄기·광고 동의 철회 (detail에 바꾼 값)
}