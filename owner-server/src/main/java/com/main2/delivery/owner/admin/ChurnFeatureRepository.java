package com.main2.delivery.owner.admin;

import java.sql.ResultSetMetaData;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 이탈 예측 특징 (DUDU-130): 고객별 행동 로그를 SQL 한 번으로 모음 (GROUP BY user_id)
// 칸 이름(AS)이 곧 ml-python ChurnFeatures 필드 이름 → 칸을 그대로 Map 으로 옮겨 보냄
// 기간은 [start, end). 마지막 14일·마지막 주문 후 지난 날은 end 기준
@Repository
@RequiredArgsConstructor
public class ChurnFeatureRepository {

    // 기간 안 행동이 하나라도 있는 고객만 나옴 (기간 내내 아무것도 안 한 고객은 이미 떠난 고객이라 대상에서 빠짐)
    // + 마지막 접속이 activeDays 안인 고객만 (DUDU-136): 30일 넘게 안 들어온 고객은 이미 떠난 고객 → 확률 100%로 목록을 채우지 않게
    private static final String FEATURES_SQL = "SELECT user_id, "
            + "SUM(activity_type = 'ORDER_CREATE') AS orders, "
            + "SUM(activity_type = 'ORDER_CREATE' AND occurred_at >= ?) AS orders_recent14, "
            + "COALESCE(TIMESTAMPDIFF(SECOND, MAX(CASE WHEN activity_type = 'ORDER_CREATE' THEN occurred_at END), ?) / 86400, ?) "
            + "  AS days_since_last_order, "
            + "SUM(activity_type = 'ORDER_CANCEL') AS order_cancel, "
            + "SUM(activity_type = 'REORDER') AS reorder, "
            + "TIMESTAMPDIFF(SECOND, MAX(occurred_at), ?) / 86400 AS days_since_last_activity, "
            + "COUNT(DISTINCT DATE(occurred_at)) AS active_days, "
            + "SUM(occurred_at >= ?) AS activity_recent14, "
            + "COUNT(*) AS activity_total, "
            + "SUM(activity_type = 'APP_OPEN') AS app_open, "
            + "SUM(activity_type = 'STORE_VIEW') AS store_view, "
            + "SUM(activity_type = 'SEARCH') AS search, "
            + "SUM(activity_type = 'CART_ADD') AS cart_add, "
            + "SUM(activity_type = 'CART_CLEAR') AS cart_clear, "
            + "SUM(activity_type = 'COUPON_ISSUE') AS coupon_issue, "
            + "SUM(activity_type = 'FAVORITE_ADD') AS favorite_add, "
            + "SUM(activity_type = 'FAVORITE_REMOVE') AS favorite_remove, "
            + "SUM(activity_type = 'REVIEW_WRITE') AS review_write, "
            + "SUM(activity_type = 'TRACKING_VIEW') AS tracking_view, "
            + "SUM(activity_type = 'ORDER_REJECTED') AS order_rejected, "
            + "SUM(activity_type = 'PAYMENT_FAIL') AS payment_fail, "
            + "SUM(activity_type = 'ADDRESS_DELETE') AS address_delete, "
            + "SUM(activity_type = 'NOTIFICATION_SETTING_CHANGE') AS notification_change "
            + "FROM user_activity_log WHERE occurred_at >= ? AND occurred_at < ? GROUP BY user_id "
            + "HAVING MAX(occurred_at) >= ?";

    private static final int RECENT_DAYS = 14;

    private final JdbcTemplate jdbcTemplate;

    // 고객 id → {특징 이름: 값}. 값은 정수 칸이면 long, 날 수 칸이면 double
    // activeDays: end 기준 마지막 접속이 이 안인 고객만 (학습 시점·예측 시점 같은 기준)
    public Map<Long, Map<String, Object>> features(LocalDateTime start, LocalDateTime end, int activeDays) {
        long windowDays = Duration.between(start, end).toDays();
        LocalDateTime recentStart = end.minusDays(RECENT_DAYS);
        Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
        RowCallbackHandler handler = rs -> {
            ResultSetMetaData meta = rs.getMetaData();
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 2; i <= meta.getColumnCount(); i++) {   // 1번 칸은 user_id
                String name = meta.getColumnLabel(i);
                if (name.startsWith("days_since")) {
                    row.put(name, Math.round(rs.getDouble(i) * 10) / 10.0);   // 소수 첫째 자리
                } else {
                    row.put(name, rs.getLong(i));
                }
            }
            result.put(rs.getLong("user_id"), row);
        };
        jdbcTemplate.query(FEATURES_SQL, handler,
                recentStart, end, windowDays, end, recentStart, start, end, end.minusDays(activeDays));
        return result;
    }

    // [start, end) 사이에 주문한 고객 (학습 정답: 여기 없으면 이탈)
    public Set<Long> orderedUsers(LocalDateTime start, LocalDateTime end) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT DISTINCT user_id FROM user_activity_log "
                        + "WHERE activity_type = 'ORDER_CREATE' AND occurred_at >= ? AND occurred_at < ?",
                Long.class, start, end);
        return new HashSet<>(ids);
    }
}
