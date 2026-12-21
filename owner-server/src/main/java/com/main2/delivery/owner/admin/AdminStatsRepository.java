package com.main2.delivery.owner.admin;

import java.math.BigDecimal;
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
// 기간은 전부 [start, end) : start 이상 end 미만 (end = 마지막 날 다음날 0시)
@Repository
@RequiredArgsConstructor
public class AdminStatsRepository {

    // 매출로 치는 주문 상태: 점주가 접수한 뒤부터 (결제 대기·만료, 거절, 취소는 제외)
    private static final String PAID_STATUSES = "'ACCEPTED','COOKING','COOKED','DELIVERING','DELIVERED'";

    private final JdbcTemplate jdbcTemplate;

    // ===== 대시보드 요약 =====

    public Map<String, Long> countOrdersByStatus(LocalDateTime start, LocalDateTime end) {
        return countBy("SELECT status AS k, COUNT(*) AS c FROM orders "
                + "WHERE created_at >= ? AND created_at < ? GROUP BY status", start, end);
    }

    public long sumSales(LocalDateTime start, LocalDateTime end) {
        Long sum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(total_price), 0) FROM orders "
                        + "WHERE created_at >= ? AND created_at < ? AND status IN (" + PAID_STATUSES + ")",
                Long.class, start, end);
        return sum == null ? 0 : sum;
    }

    public Map<String, Long> countDeliveriesByStatus(LocalDateTime start, LocalDateTime end) {
        return countBy("SELECT status AS k, COUNT(*) AS c FROM delivery "
                + "WHERE created_at >= ? AND created_at < ? GROUP BY status", start, end);
    }

    // 배정 → 완료 평균(분). 완료된 배달이 없으면 AVG가 NULL → null 그대로 내려감
    public Double avgDeliveryMinutes(LocalDateTime start, LocalDateTime end) {
        return jdbcTemplate.queryForObject(
                "SELECT AVG(TIMESTAMPDIFF(SECOND, assigned_at, completed_at)) / 60 FROM delivery "
                        + "WHERE completed_at >= ? AND completed_at < ? AND assigned_at IS NOT NULL",
                Double.class, start, end);
    }

    // 수수료 수익 = 중개 수수료만 (결제 수수료는 PG사 몫, 부가세는 나라 몫이라 플랫폼 수익이 아님)
    // order_settlement 는 배달 완료된 주문만 한 줄씩 (#114) → 기간 기준은 배달 완료 시각(delivered_at)
    public CommissionTotal sumCommission(LocalDateTime start, LocalDateTime end) {
        RowMapper<CommissionTotal> mapper = (rs, rowNum) -> new CommissionTotal(rs.getLong("cnt"), rs.getLong("fee"));
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(commission_fee), 0) AS fee FROM order_settlement "
                        + "WHERE delivered_at >= ? AND delivered_at < ?",
                mapper, start, end);
    }

    // 건수·합계를 한 번에 돌려주려고 (쿼리 한 번)
    public record CommissionTotal(long count, long fee) {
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

    // ===== 진행 중 배달 (관제 경로 표시) =====
    // 배차 대기·가게로·고객에게. idx_delivery_status(status, created_at) 범위로 읽음
    // 로봇은 배차 전이면 없어서 LEFT JOIN
    public List<ActiveDeliveryRow> findActiveDeliveries() {
        String sql = "SELECT d.delivery_id, d.order_id, d.status, d.robot_id, r.name AS robot_name, s.store_name, "
                + "d.pickup_lat, d.pickup_lng, d.dropoff_lat, d.dropoff_lng "
                + "FROM delivery d "
                + "JOIN orders o ON o.order_id = d.order_id "
                + "JOIN store s ON s.store_id = o.store_id "
                + "LEFT JOIN robot r ON r.robot_id = d.robot_id "
                + "WHERE d.status IN ('WAITING', 'ASSIGNED', 'DELIVERING') "
                + "ORDER BY d.delivery_id";
        RowMapper<ActiveDeliveryRow> mapper = (rs, rowNum) -> new ActiveDeliveryRow(
                rs.getLong("delivery_id"),
                rs.getLong("order_id"),
                rs.getString("status"),
                rs.getObject("robot_id") == null ? null : rs.getLong("robot_id"),
                rs.getString("robot_name"),
                rs.getString("store_name"),
                rs.getBigDecimal("pickup_lat"),
                rs.getBigDecimal("pickup_lng"),
                rs.getBigDecimal("dropoff_lat"),
                rs.getBigDecimal("dropoff_lng"));
        return jdbcTemplate.query(sql, mapper);
    }

    // 쿼리 한 줄 (응답 DTO는 여기에 Redis 경로를 붙여서 만듦)
    public record ActiveDeliveryRow(Long deliveryId, Long orderId, String status, Long robotId, String robotName,
            String storeName, BigDecimal pickupLat, BigDecimal pickupLng, BigDecimal dropoffLat, BigDecimal dropoffLng) {
    }

    // ===== 배차 방식 비교 =====
    // 시도 한 줄 = 배차 명령 하나. 주문 수는 중복 제거, 거리·대기 시간은 수락된 시도 기준
    // 대기 시간 = 배달 생성(조리 완료를 받은 시각) → 로봇 배정
    public List<DispatchMethodStatResponse> dispatchStats(LocalDateTime start, LocalDateTime end) {
        String sql = "SELECT a.dispatch_method AS method, "
                + "COUNT(DISTINCT a.order_id) AS orders, "
                + "COUNT(*) AS attempts, "
                + "SUM(CASE WHEN a.result = 'REJECTED' THEN 1 ELSE 0 END) AS rejected, "
                + "AVG(CASE WHEN a.result = 'ACCEPTED' THEN a.distance_m END) AS avg_distance, "
                + "AVG(CASE WHEN a.result = 'ACCEPTED' THEN TIMESTAMPDIFF(SECOND, d.created_at, d.assigned_at) END) AS avg_wait "
                + "FROM dispatch_attempt a JOIN delivery d ON d.delivery_id = a.delivery_id "
                + "WHERE a.attempted_at >= ? AND a.attempted_at < ? "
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
        return jdbcTemplate.query(sql, mapper, start, end);
    }

    // ===== 행동 로그 =====

    // 기간 안에서 최신순, 커서 방식 (OFFSET 안 씀: 앞 페이지를 읽고 버리지 않고, 새 로그가 들어와도 페이지가 안 밀림)
    // 정렬 (occurred_at DESC, log_id DESC) = 인덱스 순서 그대로 (보조 인덱스 끝엔 PK가 자동으로 붙음)
    //   사용자 조건 → idx_activity_user_time (user_id, occurred_at, [log_id])
    //   종류 조건   → idx_activity_type_time (activity_type, occurred_at, [log_id])
    //   조건 없음   → idx_activity_time (occurred_at, [log_id])  (V28)
    //   → 어느 경우든 인덱스에서 그 위치로 바로 가서 limit 개만 읽음, 정렬 작업(filesort) 없음
    // 커서: "마지막으로 본 줄보다 오래된 것" = 시각이 더 이르거나, 시각이 같으면 log_id 가 더 작은 것
    //   앞의 occurred_at <= ? 는 MySQL이 인덱스 범위로 바로 쓰게 하려고 (OR만 있으면 범위 검색을 못 할 때가 있음)
    // 값은 전부 ?로 넘겨서 SQL 인젝션 막음
    public List<ActivityLogResponse> findActivityLogs(LocalDateTime start, LocalDateTime end, Long userId, String type,
            LocalDateTime cursorTime, Long cursorId, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT log_id, user_id, activity_type, target_id, detail, occurred_at FROM user_activity_log "
                        + "WHERE occurred_at >= ? AND occurred_at < ?");
        List<Object> params = new ArrayList<>();
        params.add(start);
        params.add(end);
        if (userId != null) {
            sql.append(" AND user_id = ?");
            params.add(userId);
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND activity_type = ?");
            params.add(type);
        }
        if (cursorTime != null && cursorId != null) {
            sql.append(" AND occurred_at <= ? AND (occurred_at < ? OR log_id < ?)");
            params.add(cursorTime);
            params.add(cursorTime);
            params.add(cursorId);
        }
        sql.append(" ORDER BY occurred_at DESC, log_id DESC LIMIT ?");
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

    public Map<String, Long> countActivitiesByType(LocalDateTime start, LocalDateTime end) {
        return countBy("SELECT activity_type AS k, COUNT(*) AS c FROM user_activity_log "
                + "WHERE occurred_at >= ? AND occurred_at < ? GROUP BY activity_type ORDER BY c DESC", start, end);
    }

    // "k(이름), c(건수)" 두 칸짜리 결과를 순서 유지한 Map으로
    private Map<String, Long> countBy(String sql, Object... args) {
        Map<String, Long> result = new LinkedHashMap<>();
        RowCallbackHandler handler = rs -> result.put(rs.getString("k"), rs.getLong("c"));
        jdbcTemplate.query(sql, handler, args);
        return result;
    }
}
