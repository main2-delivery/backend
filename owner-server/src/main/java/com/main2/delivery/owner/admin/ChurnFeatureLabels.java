package com.main2.delivery.owner.admin;

import java.util.Map;

// 이탈 예측 특징 이름 → 화면용 한국어 (DUDU-130)
// ml-python 은 특징 이름(orders_recent14)만 돌려줌 → 관리자 화면·인사이트에는 "최근 14일 주문 0건"처럼
final class ChurnFeatureLabels {

    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("orders", "60일 주문"),
            Map.entry("orders_recent14", "최근 14일 주문"),
            Map.entry("days_since_last_order", "마지막 주문 후"),
            Map.entry("order_cancel", "주문 취소"),
            Map.entry("reorder", "재주문"),
            Map.entry("days_since_last_activity", "마지막 접속 후"),
            Map.entry("active_days", "활동한 날"),
            Map.entry("activity_recent14", "최근 14일 활동"),
            Map.entry("activity_total", "60일 활동"),
            Map.entry("app_open", "앱 열기"),
            Map.entry("store_view", "가게 보기"),
            Map.entry("search", "검색"),
            Map.entry("cart_add", "장바구니 담기"),
            Map.entry("cart_clear", "장바구니 비우기"),
            Map.entry("coupon_issue", "쿠폰 받기"),
            Map.entry("favorite_add", "찜하기"),
            Map.entry("favorite_remove", "찜 해제"),
            Map.entry("review_write", "리뷰 작성"),
            Map.entry("tracking_view", "배달 추적 보기"),
            Map.entry("order_rejected", "주문 거절당함"),
            Map.entry("payment_fail", "결제 실패"),
            Map.entry("address_delete", "주소 삭제"),
            Map.entry("notification_change", "알림 설정 변경"));

    private ChurnFeatureLabels() {
    }

    static String label(String name) {
        return LABELS.getOrDefault(name, name);
    }

    // "최근 14일 주문 0건", "마지막 주문 후 41일", "결제 실패 2회"
    static String describe(String name, Object value) {
        String label = label(name);
        if (value == null) {
            return label;
        }
        if (name.startsWith("days_since")) {
            return label + " " + Math.round(((Number) value).doubleValue()) + "일";
        }
        long count = ((Number) value).longValue();
        if (name.startsWith("orders") || name.equals("active_days")) {
            return label + " " + count + (name.equals("active_days") ? "일" : "건");
        }
        return label + " " + count + "회";
    }
}
