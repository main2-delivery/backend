package com.main2.delivery.store.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

// [목적] 자동 발주 (DUDU-42): 가게 설정, 재료 후보, 하루 사용량, 자동 발주 계산 기록
@Repository
@RequiredArgsConstructor
public class AutoOrderRepository {
    private final JdbcClient jdbcClient;

    private static final RowMapper<AutoOrderCandidate> CANDIDATE = (rs, n) -> new AutoOrderCandidate(
            rs.getLong("ingredient_id"), rs.getString("name"), rs.getString("unit"), rs.getLong("stock"),
            rs.getLong("safety_stock"), rs.getObject("auto_order", Boolean.class),
            rs.getObject("created_on", LocalDate.class), rs.getBoolean("in_recipe"),
            rs.getObject("supplier_id", Long.class), rs.getString("supplier_name"),
            rs.getObject("lead_time_days", Integer.class), rs.getObject("pack_qty", Long.class),
            rs.getString("pack_name"), rs.getLong("incoming"));

    // ── 설정 ──
    public boolean isEnabled(){
        return jdbcClient.sql("SELECT enabled FROM " + TenantContext.table("auto_order_setting") + " WHERE setting_id = 1")
                .query(Boolean.class).optional().orElse(false);
    }

    // [목적] 자동 발주 계산은 이 줄을 잠그고 한 번에 하나씩 (같은 거래처 초안이 두 장 생기지 않게)
    public boolean lockAndCheckEnabled(){
        return jdbcClient.sql("SELECT enabled FROM " + TenantContext.table("auto_order_setting") + " WHERE setting_id = 1 FOR UPDATE")
                .query(Boolean.class).optional().orElse(false);
    }

    public void setEnabled(boolean enabled){
        jdbcClient.sql("UPDATE " + TenantContext.table("auto_order_setting") + " SET enabled = ? WHERE setting_id = 1")
                .param(enabled).update();
    }

    // ── 재료 ──
    // [목적] 삭제 안 된 재료 전부 + 자동 발주 판단에 필요한 값
    public List<AutoOrderCandidate> findCandidates(){
        String sql = "SELECT i.ingredient_id, i.name, i.unit, i.stock, i.safety_stock, i.auto_order,"
                + " DATE(i.created_at) AS created_on,"
                + " EXISTS (SELECT 1 FROM " + TenantContext.table("recipe_item") + " r JOIN " + TenantContext.table("menu")
                + "   m ON m.menu_id = r.menu_id WHERE r.ingredient_id = i.ingredient_id AND m.deleted_at IS NULL) AS in_recipe,"
                + " s.supplier_id, s.name AS supplier_name, s.lead_time_days, l.pack_qty, l.pack_name,"
                + " COALESCE((SELECT SUM(GREATEST(pi.ordered_qty - pi.received_qty, 0))"
                + "   FROM " + TenantContext.table("purchase_order_item") + " pi JOIN " + TenantContext.table("purchase_order")
                + "   p ON p.purchase_order_id = pi.purchase_order_id"
                + "   WHERE pi.ingredient_id = i.ingredient_id AND p.status IN ('CONFIRMED', 'PARTIALLY_RECEIVED')), 0) AS incoming"
                + " FROM " + TenantContext.table("ingredient") + " i"
                + " LEFT JOIN " + TenantContext.table("ingredient_supplier") + " l ON l.ingredient_id = i.ingredient_id AND l.is_default = 1"
                + " LEFT JOIN " + TenantContext.table("supplier") + " s ON s.supplier_id = l.supplier_id AND s.deleted_at IS NULL"
                + " WHERE i.deleted_at IS NULL ORDER BY i.ingredient_id";
        return jdbcClient.sql(sql).query(CANDIDATE).list();
    }

    public int setIngredientAutoOrder(Long ingredientId, Boolean autoOrder){
        return jdbcClient.sql("UPDATE " + TenantContext.table("ingredient") + " SET auto_order = ? WHERE ingredient_id = ? AND deleted_at IS NULL")
                .params(autoOrder, ingredientId).update();
    }

    public int setSupplierLeadTime(Long supplierId, Integer leadTimeDays){
        return jdbcClient.sql("UPDATE " + TenantContext.table("supplier") + " SET lead_time_days = ? WHERE supplier_id = ? AND deleted_at IS NULL")
                .params(leadTimeDays, supplierId).update();
    }

    // [목적] [from, to) 기간의 재료·날짜별 사용량 = 주문 차감 − 취소 복원 (원장 delta 부호를 뒤집음)
    public Map<Long, Map<LocalDate, Long>> findDailyUsage(LocalDate from, LocalDate to){
        String sql = "SELECT ingredient_id, DATE(created_at) AS d, -SUM(delta) AS used FROM " + TenantContext.table("stock_ledger")
                + " WHERE type IN ('DEDUCT', 'RESTORE') AND created_at >= ? AND created_at < ?"
                + " GROUP BY ingredient_id, DATE(created_at)";
        Map<Long, Map<LocalDate, Long>> out = new HashMap<>();
        jdbcClient.sql(sql).params(from.atStartOfDay(), to.atStartOfDay()).query((rs, n) -> {
            out.computeIfAbsent(rs.getLong("ingredient_id"), k -> new HashMap<>())
                    .put(rs.getObject("d", LocalDate.class), rs.getLong("used"));
            return null;
        }).list();
        return out;
    }

    // [목적] 이 재료가 들어온 날 (최근 것부터, 하루 한 번으로 셈). N(며칠치) 계산용
    public List<LocalDate> findInboundDates(Long ingredientId, int limit){
        String sql = "SELECT DISTINCT DATE(created_at) AS d FROM " + TenantContext.table("stock_ledger")
                + " WHERE ingredient_id = ? AND type = 'INBOUND' ORDER BY d DESC LIMIT ?";
        return jdbcClient.sql(sql).params(ingredientId, limit).query(LocalDate.class).list();
    }

    // ── 계산 기록 ──
    public record OpenDraft(Long purchaseOrderId, LocalDate lastPlannedOn) {
    }

    // [목적] 이 거래처의 아직 확정 안 된 자동 발주 초안 (있으면 새로 만들지 않고 고침)
    public Optional<OpenDraft> findOpenDraft(Long supplierId){
        String sql = "SELECT p.purchase_order_id, DATE(MAX(a.created_at)) AS last_planned_on"
                + " FROM " + TenantContext.table("auto_order_plan") + " a JOIN " + TenantContext.table("purchase_order")
                + " p ON p.purchase_order_id = a.purchase_order_id"
                + " WHERE a.supplier_id = ? AND p.status = 'DRAFT'"
                + " GROUP BY p.purchase_order_id ORDER BY p.purchase_order_id DESC LIMIT 1";
        return jdbcClient.sql(sql).param(supplierId)
                .query((rs, n) -> new OpenDraft(rs.getLong("purchase_order_id"), rs.getObject("last_planned_on", LocalDate.class)))
                .optional();
    }

    // [목적] 이 거래처를 마지막으로 계산한 날 (초안을 점주가 취소했어도 그날은 다시 만들지 않게)
    public Optional<LocalDate> findLastPlannedOn(Long supplierId){
        return jdbcClient.sql("SELECT DATE(MAX(created_at)) FROM " + TenantContext.table("auto_order_plan") + " WHERE supplier_id = ?")
                .param(supplierId).query(LocalDate.class).optional();
    }

    // [목적] 오늘 이 거래처 계산에서 실제로 발주량을 낸 재료 (이미 초안에 들어간 재료)
    //  새로 안전재고 밑으로 내려간 재료가 여기 없으면 오늘 계산했어도 다시 계산한다
    public java.util.Set<Long> findOrderedToday(Long supplierId, LocalDate today){
        String sql = "SELECT DISTINCT i.ingredient_id FROM " + TenantContext.table("auto_order_plan") + " a JOIN "
                + TenantContext.table("auto_order_plan_item") + " i ON i.plan_id = a.plan_id"
                + " WHERE a.supplier_id = ? AND a.created_at >= ? AND i.pack_count > 0";
        return new java.util.HashSet<>(jdbcClient.sql(sql).params(supplierId, today.atStartOfDay()).query(Long.class).list());
    }

    public Long insertPlan(Long purchaseOrderId, Long supplierId, Long triggerIngredientId, String modelAction){
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcClient.sql("INSERT INTO " + TenantContext.table("auto_order_plan")
                        + " (purchase_order_id, supplier_id, trigger_ingredient_id, model_action) VALUES (?, ?, ?, ?)")
                .params(purchaseOrderId, supplierId, triggerIngredientId, modelAction).update(keys);
        return keys.getKey().longValue();
    }

    public void insertPlanItem(Long planId, AutoOrderPlanItemRow item){
        jdbcClient.sql("INSERT INTO " + TenantContext.table("auto_order_plan_item")
                        + " (plan_id, ingredient_id, method, history_days, horizon_days, forecast_total, daily, stock, incoming,"
                        + " safety_stock, order_qty, pack_count) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
                .params(planId, item.ingredientId(), item.method(), item.historyDays(), item.horizonDays(), item.forecastTotal(),
                        item.daily(), item.stock(), item.incoming(), item.safetyStock(), item.orderQty(), item.packCount())
                .update();
    }

    public record PlanRow(Long planId, Long purchaseOrderId, Long supplierId, Long triggerIngredientId, String modelAction,
                          LocalDateTime createdAt) {
    }

    // [목적] 발주서 초안을 마지막으로 만든·고친 자동 발주 계산 (화면에서 "왜 이만큼인지" 보여 주기)
    public Optional<PlanRow> findLatestPlan(Long purchaseOrderId){
        String sql = "SELECT plan_id, purchase_order_id, supplier_id, trigger_ingredient_id, model_action, created_at FROM "
                + TenantContext.table("auto_order_plan") + " WHERE purchase_order_id = ? ORDER BY plan_id DESC LIMIT 1";
        return jdbcClient.sql(sql).param(purchaseOrderId).query((rs, n) -> new PlanRow(rs.getLong("plan_id"),
                rs.getObject("purchase_order_id", Long.class), rs.getLong("supplier_id"), rs.getLong("trigger_ingredient_id"),
                rs.getString("model_action"), rs.getObject("created_at", LocalDateTime.class))).optional();
    }

    public List<AutoOrderPlanItemRow> findPlanItems(Long planId){
        String sql = "SELECT a.*, i.name, i.unit FROM " + TenantContext.table("auto_order_plan_item") + " a JOIN "
                + TenantContext.table("ingredient") + " i ON i.ingredient_id = a.ingredient_id WHERE a.plan_id = ? ORDER BY a.ingredient_id";
        return jdbcClient.sql(sql).param(planId).query((rs, n) -> new AutoOrderPlanItemRow(rs.getLong("ingredient_id"),
                rs.getString("name"), rs.getString("unit"), rs.getString("method"), rs.getInt("history_days"),
                rs.getInt("horizon_days"), rs.getLong("forecast_total"), rs.getString("daily"), rs.getLong("stock"),
                rs.getLong("incoming"), rs.getLong("safety_stock"), rs.getLong("order_qty"), rs.getLong("pack_count"))).list();
    }

    // [목적] 자동 발주가 만든 발주서 번호 전부 (발주서 목록에서 '자동' 표시용)
    public List<Long> findAutoPurchaseOrderIds(){
        return jdbcClient.sql("SELECT DISTINCT purchase_order_id FROM " + TenantContext.table("auto_order_plan")
                + " WHERE purchase_order_id IS NOT NULL").query(Long.class).list();
    }
}
