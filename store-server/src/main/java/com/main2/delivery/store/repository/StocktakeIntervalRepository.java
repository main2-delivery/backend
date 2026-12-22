package com.main2.delivery.store.repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

// [목적] 실사 구간 (보정 계산 입력). 실사를 저장할 때 한 줄씩 쌓고, 계산할 때 재료의 구간 전부를 읽음
@Repository
@RequiredArgsConstructor
public class StocktakeIntervalRepository {
    private final JdbcClient jdbcClient;

    // [목적] 이번 실사 바로 앞의 "센 기록" = 직전 실사(ADJUST·STOCKTAKE) 또는 처음 등록(INITIAL)
    public Optional<CountPoint> findPreviousCount(Long ingredientId, Long beforeLedgerId){
        String sql = "SELECT ledger_id, stock_after, created_at FROM " + TenantContext.table("stock_ledger")
                + " WHERE ingredient_id = ? AND ledger_id < ?"
                + " AND (type = 'INITIAL' OR (type = 'ADJUST' AND reason = 'STOCKTAKE'))"
                + " ORDER BY ledger_id DESC LIMIT 1";
        return jdbcClient.sql(sql).params(ingredientId, beforeLedgerId)
                .query((rs, n) -> new CountPoint(rs.getLong("ledger_id"), rs.getLong("stock_after"),
                        rs.getObject("created_at", LocalDateTime.class)))
                .optional();
    }

    // [목적] 원장 한 줄의 센 기록 (방금 넣은 실사 줄의 시각을 읽을 때)
    public CountPoint findCount(Long ledgerId){
        String sql = "SELECT ledger_id, stock_after, created_at FROM " + TenantContext.table("stock_ledger") + " WHERE ledger_id = ?";
        return jdbcClient.sql(sql).param(ledgerId)
                .query((rs, n) -> new CountPoint(rs.getLong("ledger_id"), rs.getLong("stock_after"),
                        rs.getObject("created_at", LocalDateTime.class)))
                .single();
    }

    // [목적] 두 센 기록 사이(양 끝 제외)의 입고 합, 사유 있는 조정으로 줄어든 양
    public long[] sumBetween(Long ingredientId, Long fromLedgerId, Long toLedgerId){
        String sql = "SELECT COALESCE(SUM(CASE WHEN type = 'INBOUND' THEN delta END), 0) AS inbound,"
                + " COALESCE(SUM(CASE WHEN type = 'ADJUST' AND reason <> 'STOCKTAKE' THEN -delta END), 0) AS explained"
                + " FROM " + TenantContext.table("stock_ledger")
                + " WHERE ingredient_id = ? AND ledger_id > ? AND ledger_id < ?";
        return jdbcClient.sql(sql).params(ingredientId, fromLedgerId, toLedgerId)
                .query((rs, n) -> new long[]{rs.getLong("inbound"), rs.getLong("explained")})
                .single();
    }

    // [목적] 두 시각 사이(앞 제외, 뒤 포함)에 처리한 주문의 메뉴별 판매 수 (모든 메뉴)
    public Map<Long, Long> soldBetween(LocalDateTime fromExclusive, LocalDateTime toInclusive){
        String sql = "SELECT i.menu_id, SUM(i.quantity) AS qty"
                + " FROM " + TenantContext.table("order_deduction_item") + " i"
                + " JOIN " + TenantContext.table("order_deduction") + " o ON o.order_id = i.order_id"
                + " WHERE o.created_at > ? AND o.created_at <= ?"
                + " GROUP BY i.menu_id";
        Map<Long, Long> sold = new HashMap<>();
        jdbcClient.sql(sql).params(fromExclusive, toInclusive)
                .query((rs, n) -> sold.put(rs.getLong("menu_id"), rs.getLong("qty")))
                .list();
        return sold;
    }

    // [목적] 구간 한 줄 + 메뉴별 판매 수 저장. 같은 실사(end_ledger_id)로 두 번 들어오면 UNIQUE 로 막힘
    public Long insert(StocktakeInterval iv){
        String sql = "INSERT INTO " + TenantContext.table("stocktake_interval")
                + " (ingredient_id, start_ledger_id, end_ledger_id, start_at, end_at, start_stock, end_stock, inbound, explained, actual_usage)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcClient.sql(sql).params(iv.ingredientId(), iv.startLedgerId(), iv.endLedgerId(), iv.startAt(), iv.endAt(),
                iv.startStock(), iv.endStock(), iv.inbound(), iv.explained(), iv.actualUsage()).update(keys);
        Long intervalId = keys.getKey().longValue();
        String soldSql = "INSERT INTO " + TenantContext.table("stocktake_interval_sold") + " (interval_id, menu_id, quantity) VALUES (?, ?, ?)";
        for (Map.Entry<Long, Long> e : iv.sold().entrySet()){
            jdbcClient.sql(soldSql).params(intervalId, e.getKey(), e.getValue()).update();
        }
        return intervalId;
    }

    // [목적] 재료의 실사 구간 전부 (오래된 것부터) + 구간별 판매 수
    public List<StocktakeInterval> findAll(Long ingredientId){
        String sql = "SELECT interval_id, ingredient_id, start_ledger_id, end_ledger_id, start_at, end_at,"
                + " start_stock, end_stock, inbound, explained, actual_usage"
                + " FROM " + TenantContext.table("stocktake_interval")
                + " WHERE ingredient_id = ? ORDER BY interval_id";
        List<StocktakeInterval> rows = jdbcClient.sql(sql).param(ingredientId).query((rs, n) -> new StocktakeInterval(
                rs.getLong("interval_id"), rs.getLong("ingredient_id"), rs.getLong("start_ledger_id"), rs.getLong("end_ledger_id"),
                rs.getObject("start_at", LocalDateTime.class), rs.getObject("end_at", LocalDateTime.class),
                rs.getLong("start_stock"), rs.getLong("end_stock"), rs.getLong("inbound"), rs.getLong("explained"),
                rs.getLong("actual_usage"), new HashMap<>())).list();
        if (rows.isEmpty()){
            return List.of();
        }
        Map<Long, StocktakeInterval> byId = new LinkedHashMap<>();
        rows.forEach(r -> byId.put(r.intervalId(), r));
        String soldSql = "SELECT s.interval_id, s.menu_id, s.quantity FROM " + TenantContext.table("stocktake_interval_sold") + " s"
                + " JOIN " + TenantContext.table("stocktake_interval") + " v ON v.interval_id = s.interval_id"
                + " WHERE v.ingredient_id = ?";
        jdbcClient.sql(soldSql).param(ingredientId).query((rs, n) ->
                byId.get(rs.getLong("interval_id")).sold().put(rs.getLong("menu_id"), rs.getLong("quantity"))).list();
        return new ArrayList<>(byId.values());
    }

    // [목적] 센 기록 한 점: 원장 줄, 센 재고, 시각
    public record CountPoint(Long ledgerId, Long stock, LocalDateTime at) {
    }
}
