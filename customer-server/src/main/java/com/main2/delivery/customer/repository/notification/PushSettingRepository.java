package com.main2.delivery.customer.repository.notification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 알림 수신 설정 읽기 (컬럼은 현우 V17, user 엔티티는 건드리지 않고 SQL로 직접 읽음)
@Repository
@RequiredArgsConstructor
public class PushSettingRepository {

    private final NamedParameterJdbcTemplate jdbc;

    // 여러 고객의 설정 (userId → 설정). 없는 사람은 결과에 안 들어감
    public Map<Long, PushSetting> findByUserIds(Collection<Long> userIds) {
        Map<Long, PushSetting> result = new HashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return result;
        }
        String sql = "SELECT user_id, order_push, review_push, marketing_push, night_push "
                + "FROM `user` WHERE user_id IN (:ids)";
        jdbc.query(sql, new MapSqlParameterSource("ids", userIds), rs -> {
            PushSetting setting = new PushSetting(
                    rs.getBoolean("order_push"),
                    rs.getBoolean("review_push"),
                    rs.getBoolean("marketing_push"),
                    rs.getBoolean("night_push"));
            result.put(rs.getLong("user_id"), setting);
        });
        return result;
    }

    // 혜택 알림에 동의한 활성 고객 번호 전부 (타임딜·쿠폰 오픈 알림 대상)
    public List<Long> findMarketingUserIds() {
        String sql = "SELECT user_id FROM `user` WHERE marketing_push = TRUE AND status = 'ACTIVE'";
        List<Long> ids = new ArrayList<>();
        jdbc.query(sql, new MapSqlParameterSource(), rs -> {
            ids.add(rs.getLong("user_id"));
        });
        return ids;
    }
}
