package com.main2.delivery.owner.admin;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.main2.delivery.owner.admin.dto.ActivityLogResponse;
import com.main2.delivery.owner.admin.dto.AdminRobotResponse;
import com.main2.delivery.owner.admin.dto.DispatchMethodStatResponse;

import lombok.RequiredArgsConstructor;

// 관리자 대시보드 조회 (#53). 전부 읽기 전용 집계라 JPA 대신 SQL로 바로
//   - 상태별 건수·평균 같은 결과는 엔티티 모양이 아님
//   - 행동 로그 테이블은 AOP가 JdbcTemplate으로 넣는 기록용이라 엔티티가 없음
// 로봇·배달·배차 시도는 배달 서버가 쓰는 테이블이지만 같은 DB라 업주 서버가 바로 읽음 (배달 서버 호출 X)
@Repository
@RequiredArgsConstructor
public class AdminStatsRepository {

    // 매출로 치는 주문 상태: 점주가 접수한 뒤부터 (결제 대기·만료, 거절, 취소는 제외)
    private static final String PAID_STATUSES = "'ACCEPTED','COOKING','COOKED','DELIVERING','DELIVERED'";

    private final JdbcTemplate jdbcTemplate;

    // ===== 대시보드 요약 =====

    public Map<String, Long> countOrdersByStatus(LocalDateTime from) {
        return countBy("SELECT status AS k, COUNT(*) AS c FROM orders WHERE created_at >= ? GROUP BY status", from);
    }

    public long sumSales(LocalDateTime from) {
        Long sum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(total_price), 0) FROM orders WHERE created_at >= ? AND status IN (" + PAID_STATUSES + ")",
                Long.class, from);
        return sum == null ? 0 : sum;
    }

    public Map<String, Long> countDeliveriesByStatus(LocalDateTime from) {
        return countBy("SELECT status AS k, COUNT(*) AS c FROM delivery WHERE created_at >= ? GROUP BY status", from);
    }

    // 배정 → 완료 평균(분). 완료된 배달이 없으면 AVG가 NULL → null 그대로 내려감
    public Double avgDeliveryMinutes(LocalDateTime from) {
        return jdbcTemplate.queryForObject(
                "SELECT AVG(TIMESTAMPDIFF(SECOND, assigned_at, completed_at)) / 60 FROM delivery "
                        + "WHERE completed_at >= ? AND assigned_at IS NOT NULL",
                Double.class, from);
    }

    public Map<String, Long> countRobotsByStatus() {
        return countBy("SELECT status AS k, COUNT(*) AS c FROM robot GROUP BY status");
    }

    // ===== 로봇 =====

    public List<AdminRobotResponse> findRobots() {
        RowMapper<AdminRobotResponse> mapper = (rs, rowNum) -> AdminRobotResponse.builder()
                .robotId(rs.getLong("robot_id"))
                .name(rs.getString("name"))
                .type(rs.getString("type"))
                .status(rs.getString("status"))
                .lat(rs.getBigDecimal("lat"))
                .lng(rs.getBigDecimal("lng"))
                .battery(rs.getInt("battery"))
                .build();
        return jdbcTemplate.query(
                "SELECT robot_id, name, type, status, lat, lng, battery FROM robot ORDER BY robot_id", mapper);
    }

    // ===== 배차 방식 비교 =====
    // 시도 한 줄 = 배차 명령 하나. 주문 수는 중복 제거, 거리·대기 시간은 수락된 시도 기준
    // 대기 시간 = 배달 생성(조리 완료를 받은 시각) → 로봇 배정
    public List<DispatchMethodStatResponse> dispatchStats(LocalDateTime from) {
        String sql = "SELECT a.dispatch_method AS method, "
                + "COUNT(DISTINCT a.order_id) AS orders, "
                + "COUNT(*) AS attempts, "
                + "SUM(CASE WHEN a.result = 'REJECTED' THEN 1 ELSE 0 END) AS rejected, "
                + "AVG(CASE WHEN a.result = 'ACCEPTED' THEN a.distance_m END) AS avg_distance, "
                + "AVG(CASE WHEN a.result = 'ACCEPTED' THEN TIMESTAMPDIFF(SECOND, d.created_at, d.assigned_at) END) AS avg_wait "
                + "FROM dispatch_attempt a JOIN delivery d ON d.delivery_id = a.delivery_id "
                + "WHERE a.attempted_at >= ? "
                + "GROUP BY a.dispatch_method ORDER BY a.dispatch_method";
        RowMapper<DispatchMethodStatResponse> mapper = (rs, rowNum) -> {
            long orders = rs.getLong("orders");
            long attempts = rs.getLong("attempts");
            long rejected = rs.getLong("rejected");
            return DispatchMethodStatResponse.builder()
                    .method(rs.getString("method"))
                    .orders(orders)
                    .attempts(attempts)
                    .avgAttempts(orders == 0 ? 0 : (double) attempts / orders)
                    .rejectRate(attempts == 0 ? 0 : (double) rejected / attempts)
                    .avgDistanceM(rs.getObject("avg_distance") == null ? null : rs.getDouble("avg_distance"))
                    .avgWaitSeconds(rs.getObject("avg_wait") == null ? null : rs.getDouble("avg_wait"))
                    .build();
        };
        return jdbcTemplate.query(sql, mapper, from);
    }

    // ===== 행동 로그 =====

    // 조건(사용자, 행동 종류)은 있을 때만 붙임. 값은 전부 ?로 넘겨서 SQL 인젝션 막음
    public List<ActivityLogResponse> findActivityLogs(Long userId, String type, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT log_id, user_id, activity_type, target_id, detail, occurred_at FROM user_activity_log WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (userId != null) {
            sql.append(" AND user_id = ?");
            params.add(userId);
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND activity_type = ?");
            params.add(type);
        }
        sql.append(" ORDER BY log_id DESC LIMIT ?");   // log_id는 넣은 순서 = 최신순
        params.add(limit);

        RowMapper<ActivityLogResponse> mapper = (rs, rowNum) -> ActivityLogResponse.builder()
                .logId(rs.getLong("log_id"))
                .userId(rs.getLong("user_id"))
                .activityType(rs.getString("activity_type"))
                .targetId(rs.getObject("target_id") == null ? null : rs.getLong("target_id"))
                .detail(rs.getString("detail"))
                .occurredAt(rs.getTimestamp("occurred_at").toLocalDateTime())
                .build();
        return jdbcTemplate.query(sql.toString(), mapper, params.toArray());
    }

    public Map<String, Long> countActivitiesByType(LocalDateTime from) {
        return countBy("SELECT activity_type AS k, COUNT(*) AS c FROM user_activity_log "
                + "WHERE occurred_at >= ? GROUP BY activity_type ORDER BY c DESC", from);
    }

    // "k(이름), c(건수)" 두 칸짜리 결과를 순서 유지한 Map으로
    private Map<String, Long> countBy(String sql, Object... args) {
        Map<String, Long> result = new LinkedHashMap<>();
        RowCallbackHandler handler = rs -> result.put(rs.getString("k"), rs.getLong("c"));
        jdbcTemplate.query(sql, handler, args);
        return result;
    }
}
