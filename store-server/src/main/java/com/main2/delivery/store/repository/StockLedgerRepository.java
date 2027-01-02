package com.main2.delivery.store.repository;



import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.service.ledger.AdjustReason;
import com.main2.delivery.store.service.ledger.LedgerType;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository 
@RequiredArgsConstructor 
public class StockLedgerRepository {
    
    private final JdbcClient jdbcClient;

    // [목적] DB 한 줄 -> LedgerRow. type, reason은 저장된 이름으로 enum을 되찾음
    private static final RowMapper<LedgerRow> ROW_MAPPER = (rs, rowNum) -> new LedgerRow(
        rs.getLong("ledger_id"), 
        rs.getLong("ingredient_id"), 
        rs.getString("name"), 
        rs.getString("unit"), 
        LedgerType.valueOf(rs.getString("type")), 
        rs.getLong("delta"), 
        rs.getLong("stock_after"), 
        rs.getString("reason") == null ? null : AdjustReason.valueOf(rs.getString("reason")), 
        rs.getObject("inbound_id", Long.class),
        rs.getObject("order_id", Long.class),
        rs.getObject("created_at", LocalDateTime.class));

    // [목적] 원장 한 줄 추가. 원장은 추가만 한다. (수정, 삭제 메서드를 만들지 않음)
    public void insert(StockLedgerEntry entry){
        String sql = "INSERT INTO " + TenantContext.table("stock_ledger")
                + " (ingredient_id, type, delta, stock_after, reason, inbound_id, order_id)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?)";

        jdbcClient.sql(sql).params(entry.ingredientId(), entry.type().name(), entry.delta(), entry.stockAfter(), 
        entry.reason() == null ? null : entry.reason().name(),
        entry.inboundId(), entry.orderId()).update();
    }

    // [목적] 원장 한 줄 추가 + 새 원장 번호 (실사 줄은 실사 구간의 끝으로 쓰므로 번호가 필요)
    //  requestId: 조정의 멱등 키 (없으면 null). 같은 번호가 이미 있으면 DuplicateKeyException
    public Long insertReturningId(StockLedgerEntry entry, String requestId){
        String sql = "INSERT INTO " + TenantContext.table("stock_ledger")
                + " (ingredient_id, type, delta, stock_after, reason, inbound_id, order_id, request_id)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        org.springframework.jdbc.support.KeyHolder keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbcClient.sql(sql).params(entry.ingredientId(), entry.type().name(), entry.delta(), entry.stockAfter(),
                entry.reason() == null ? null : entry.reason().name(),
                entry.inboundId(), entry.orderId(), requestId).update(keys);
        return keys.getKey().longValue();
    }

    public record RequestedAdjust(Long ingredientId, long delta, long stockAfter, String reason) {
    }

    // [목적] 이 요청 번호로 이미 한 조정 (같은 요청이 또 왔을 때 첫 결과를 돌려주려고). FOR SHARE = 최신 커밋을 읽음
    public Optional<RequestedAdjust> findAdjustByRequestId(String requestId){
        String sql = "SELECT ingredient_id, delta, stock_after, reason FROM " + TenantContext.table("stock_ledger")
                + " WHERE request_id = ? FOR SHARE";
        return jdbcClient.sql(sql).param(requestId).query((rs, n) -> new RequestedAdjust(rs.getLong("ingredient_id"),
                rs.getLong("delta"), rs.getLong("stock_after"), rs.getString("reason"))).optional();
    }

    // [목적] 원장 조회 (최신순, 커서 페이징). 조건은 값이 있는 것만 WHERE에 붙임
    //      재료 이름 단위를 보여주려고 재료 표와 JOIN (삭제된 재료도 포함)
    //      inbound_id, order_id 도 같이 읽음: 원장 화면에서 "어느 입고·주문 때문인지" 따라가게
    public List<LedgerRow> search(LedgerSearch s){
        return search(s, false);
    }

    // [목적] 기간 원장 (오래된 순). 장부처럼 위에서 아래로 기초 -> 줄별 잔액 -> 기말로 읽히게
    public List<LedgerRow> searchOldestFirst(LedgerSearch s){
        return search(s, true);
    }

    // [목적] 이 시각 직전의 재고 (그 재료의 마지막 원장 줄의 stock_after). 기록이 없으면 비어 있음
    //      기간 원장의 기초(from 직전)·기말(to 다음 날 0시 직전)에 씀. (ingredient_id, ledger_id) 인덱스를 거꾸로 읽음
    public Optional<Long> findStockBefore(Long ingredientId, LocalDateTime at){
        String sql = "SELECT stock_after FROM " + TenantContext.table("stock_ledger")
                + " WHERE ingredient_id = ? AND created_at < ?"
                + " ORDER BY ledger_id DESC LIMIT 1";
        return jdbcClient.sql(sql).params(ingredientId, at).query(Long.class).optional();
    }

    private List<LedgerRow> search(LedgerSearch s, boolean oldestFirst){
        StringBuilder sql =  new StringBuilder(
            "SELECT l.ledger_id, l.ingredient_id, i.name, i.unit, l.type, l.delta, l.stock_after, l.reason, l.inbound_id, l.order_id, l.created_at"
            + " FROM " + TenantContext.table("stock_ledger") + " l"
            + " JOIN " + TenantContext.table("ingredient") + " i ON i.ingredient_id = l.ingredient_id"
            + " WHERE 1 = 1");
        
        List<Object> params = new ArrayList<>();

        if(s.ingredientId() != null){
            sql.append(" AND l.ingredient_id = ?");
            params.add(s.ingredientId());
        }

        if(s.type() != null){
            sql.append(" AND l.type = ?");
            params.add(s.type().name());
        }

        if(s.fromInclusive() != null){
            sql.append(" AND l.created_at >= ?");
            params.add(s.fromInclusive());
        }

        if(s.toExclusive() != null){
            sql.append(" AND l.created_at < ?");
            params.add(s.toExclusive());
        }

        if(s.before() != null){
            sql.append(" AND l.ledger_id < ?");
            params.add(s.before());
        }

        sql.append(oldestFirst ? " ORDER BY l.ledger_id ASC LIMIT ?" : " ORDER BY l.ledger_id DESC LIMIT ?");
        params.add(s.limit());

        return jdbcClient.sql(sql.toString()).params(params).query(ROW_MAPPER).list();
    }



    // [목적] 기간 안 주문 차감 요약: 재료별 쓴 양(차감 − 되돌림), 재료가 빠진 주문 수
    public Map<Long, Long> sumOrderUsage(LocalDateTime from, LocalDateTime to){
        String sql = "SELECT ingredient_id, -SUM(delta) AS used FROM " + TenantContext.table("stock_ledger")
                + " WHERE type IN ('DEDUCT', 'RESTORE') AND created_at >= ? AND created_at < ? GROUP BY ingredient_id";
        Map<Long, Long> out = new HashMap<>();
        jdbcClient.sql(sql).params(from, to).query((rs, n) -> out.put(rs.getLong("ingredient_id"), rs.getLong("used"))).list();
        return out;
    }

    public long countDeductedOrders(LocalDateTime from, LocalDateTime to){
        String sql = "SELECT COUNT(DISTINCT order_id) FROM " + TenantContext.table("stock_ledger")
                + " WHERE type = 'DEDUCT' AND order_id IS NOT NULL AND created_at >= ? AND created_at < ?";
        return jdbcClient.sql(sql).params(from, to).query(Long.class).single();
    }
}
