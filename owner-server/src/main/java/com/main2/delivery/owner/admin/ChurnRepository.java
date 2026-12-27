package com.main2.delivery.owner.admin;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.owner.admin.dto.ChurnCustomerResponse;
import com.main2.delivery.owner.client.ChurnMlClient;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// 이탈 예측 결과 저장·조회 (DUDU-130, V33). 행동 로그처럼 집계·기록용이라 JdbcTemplate
@Repository
@RequiredArgsConstructor
public class ChurnRepository {

    private static final int KEEP_RUNS = 30;   // 최근 30번만 남김 (예측은 다시 돌리면 되는 값)
    private static final TypeReference<Map<String, Double>> IMPORTANCE = new TypeReference<>() {
    };
    private static final TypeReference<List<ChurnMlClient.ModelScore>> SCORES = new TypeReference<>() {
    };

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    // 실행 + 고객별 예측을 한 트랜잭션으로 (중간에 실패하면 반쪽 결과가 남지 않게)
    @Transactional
    public long save(ChurnMlClient.Result result, String runKey, String triggerType, LocalDateTime ranAt,
            List<Object[]> predictionRows) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        String importance = jsonMapper.writeValueAsString(result.importance());
        String scores = jsonMapper.writeValueAsString(result.models());
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO churn_run (model_version, run_key, best_model, model_scores, auc, top10_precision, base_rate, "
                            + "train_rows, test_rows, predict_rows, importance, trigger_type, ran_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, result.modelVersion());
            ps.setString(2, runKey);
            ps.setString(3, result.bestModel());
            ps.setString(4, scores);
            ps.setBigDecimal(5, BigDecimal.valueOf(result.metrics().auc()));
            ps.setBigDecimal(6, BigDecimal.valueOf(result.metrics().top10Precision()));
            ps.setBigDecimal(7, BigDecimal.valueOf(result.metrics().baseRate()));
            ps.setInt(8, result.metrics().trainRows());
            ps.setInt(9, result.metrics().testRows());
            ps.setInt(10, predictionRows.size());
            ps.setString(11, importance);
            ps.setString(12, triggerType);
            ps.setObject(13, ranAt);
            return ps;
        }, keyHolder);
        long runId = keyHolder.getKey().longValue();

        // predictionRows: [user_id, probability, reasons, orders, days_since_last_order] → 앞에 run_id 붙여 묶음 저장
        List<Object[]> rows = new ArrayList<>(predictionRows.size());
        for (Object[] row : predictionRows) {
            rows.add(new Object[] {runId, row[0], row[1], row[2], row[3], row[4]});
        }
        jdbcTemplate.batchUpdate("INSERT INTO churn_prediction "
                + "(run_id, user_id, probability, reasons, orders, days_since_last_order) VALUES (?, ?, ?, ?, ?, ?)", rows);

        // 오래된 실행 지우기 (예측은 FK ON DELETE CASCADE 로 같이)
        jdbcTemplate.update("DELETE FROM churn_run WHERE run_id <= ?", runId - KEEP_RUNS);
        return runId;
    }

    public Optional<Run> latestRun() {
        RowMapper<Run> mapper = (rs, rowNum) -> new Run(
                rs.getLong("run_id"),
                rs.getString("model_version"),
                rs.getString("run_key"),
                rs.getString("best_model"),
                readScores(rs.getString("model_scores")),
                rs.getDouble("auc"),
                rs.getDouble("top10_precision"),
                rs.getDouble("base_rate"),
                rs.getInt("train_rows"),
                rs.getInt("test_rows"),
                rs.getInt("predict_rows"),
                readImportance(rs.getString("importance")),
                rs.getString("trigger_type"),
                rs.getObject("ran_at", LocalDateTime.class));
        List<Run> runs = jdbcTemplate.query("SELECT * FROM churn_run ORDER BY run_id DESC LIMIT 1", mapper);
        return runs.isEmpty() ? Optional.empty() : Optional.of(runs.get(0));
    }

    // 위험 높은 순 (run_id, probability 인덱스로 정렬 없이). [from, to) 구간만 (DUDU-140: 60~90%)
    public List<ChurnCustomerResponse> topCustomers(long runId, double from, double to, int limit) {
        RowMapper<ChurnCustomerResponse> mapper = (rs, rowNum) -> ChurnCustomerResponse.builder()
                .userId(rs.getLong("user_id"))
                .nickname(rs.getString("nickname"))
                .probability(rs.getDouble("probability"))
                .reasons(rs.getString("reasons"))
                .orders(rs.getInt("orders"))
                .daysSinceLastOrder(rs.getDouble("days_since_last_order"))
                .build();
        return jdbcTemplate.query("SELECT p.user_id, u.nickname, p.probability, p.reasons, p.orders, p.days_since_last_order "
                + "FROM churn_prediction p LEFT JOIN `user` u ON u.user_id = p.user_id "
                + "WHERE p.run_id = ? AND p.probability >= ? AND p.probability < ? ORDER BY p.probability DESC LIMIT ?",
                mapper, runId, from, to, limit);
    }

    // 확률이 [from, to) 인 고객 수
    public long countBetween(long runId, double from, double to) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM churn_prediction WHERE run_id = ? AND probability >= ? AND probability < ?",
                Long.class, runId, from, to);
        return count == null ? 0 : count;
    }

    private List<ChurnMlClient.ModelScore> readScores(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        return jsonMapper.readValue(json, SCORES);
    }

    private Map<String, Double> readImportance(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        return jsonMapper.readValue(json, IMPORTANCE);
    }

    public record Run(long runId, String modelVersion, String runKey, String bestModel,
            List<ChurnMlClient.ModelScore> models, double auc, double top10Precision, double baseRate,
            int trainRows, int testRows, int predictRows, Map<String, Double> importance, String triggerType,
            LocalDateTime ranAt) {
    }
}
