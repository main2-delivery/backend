package com.main2.delivery.store.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

// [목적] 보정 계산 결과 (메뉴×재료 1줄). 계산할 때마다 쌓이므로 가게별 모델 계수 기록이기도 함 (DUDU-65)
//  status: 제안이면 PENDING → APPLIED / DISMISSED / SUPERSEDED, 제안이 아니면 NONE
@Repository
@RequiredArgsConstructor
public class CorrectionSuggestionRepository {
    private final JdbcClient jdbcClient;

    private static final String COLUMNS = "s.suggestion_id, s.ingredient_id, i.name AS ingredient_name, i.unit, s.menu_id,"
            + " m.name AS menu_name, s.computed_at, s.interval_count, s.recipe_qty, s.k, s.sd, s.k_common, s.waste_per_day,"
            + " s.new_qty, s.suggest, s.status, s.responded_at";

    private static final RowMapper<CorrectionRow> ROW_MAPPER = (rs, n) -> new CorrectionRow(
            rs.getLong("suggestion_id"), rs.getLong("ingredient_id"), rs.getString("ingredient_name"), rs.getString("unit"),
            rs.getLong("menu_id"), rs.getString("menu_name"), rs.getObject("computed_at", LocalDateTime.class),
            rs.getInt("interval_count"), rs.getLong("recipe_qty"), rs.getBigDecimal("k"), rs.getBigDecimal("sd"),
            rs.getBigDecimal("k_common"), rs.getBigDecimal("waste_per_day"), rs.getLong("new_qty"), rs.getBoolean("suggest"),
            rs.getString("status"), rs.getObject("responded_at", LocalDateTime.class));

    private String from(){
        return " FROM " + TenantContext.table("correction_suggestion") + " s"
                + " JOIN " + TenantContext.table("ingredient") + " i ON i.ingredient_id = s.ingredient_id"
                + " LEFT JOIN " + TenantContext.table("menu") + " m ON m.menu_id = s.menu_id";
    }

    // [목적] 새 계산 전에, 이 재료의 아직 답 안 한 제안을 "새 계산으로 대체"로 닫음
    public void supersedePending(Long ingredientId){
        String sql = "UPDATE " + TenantContext.table("correction_suggestion")
                + " SET status = 'SUPERSEDED' WHERE ingredient_id = ? AND status = 'PENDING'";
        jdbcClient.sql(sql).param(ingredientId).update();
    }

    public void insert(Long ingredientId, Long menuId, int intervalCount, long recipeQty, double k, double sd,
                       double kCommon, double wastePerDay, long newQty, boolean suggest){
        String sql = "INSERT INTO " + TenantContext.table("correction_suggestion")
                + " (ingredient_id, menu_id, interval_count, recipe_qty, k, sd, k_common, waste_per_day, new_qty, suggest, status)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        jdbcClient.sql(sql).params(ingredientId, menuId, intervalCount, recipeQty, BigDecimal.valueOf(k), BigDecimal.valueOf(sd),
                BigDecimal.valueOf(kCommon), BigDecimal.valueOf(wastePerDay), newQty, suggest, suggest ? "PENDING" : "NONE").update();
    }

    // [목적] 점주에게 보여줄 답 안 한 제안 (삭제된 메뉴는 빼고, 최근 것부터)
    public List<CorrectionRow> findPending(){
        String sql = "SELECT " + COLUMNS + from() + " WHERE s.status = 'PENDING' AND m.deleted_at IS NULL ORDER BY s.suggestion_id DESC";
        return jdbcClient.sql(sql).query(ROW_MAPPER).list();
    }

    public Optional<CorrectionRow> findByIdForUpdate(Long suggestionId){
        String sql = "SELECT " + COLUMNS + from() + " WHERE s.suggestion_id = ? FOR UPDATE";
        return jdbcClient.sql(sql).param(suggestionId).query(ROW_MAPPER).optional();
    }

    public void respond(Long suggestionId, String status){
        String sql = "UPDATE " + TenantContext.table("correction_suggestion")
                + " SET status = ?, responded_at = CURRENT_TIMESTAMP WHERE suggestion_id = ?";
        jdbcClient.sql(sql).params(status, suggestionId).update();
    }
}
