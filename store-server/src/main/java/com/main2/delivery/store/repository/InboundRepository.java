package com.main2.delivery.store.repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class InboundRepository {
    private final JdbcClient jdbcClient;

    private static final RowMapper<InboundRow> ROW_MAPPER = (rs, rowNum) -> new InboundRow(
            rs.getLong("inbound_id"),
            rs.getObject("supplier_id", Long.class),     // NULL 이면 null (getLong 은 0 이 됨)
            rs.getString("supplier_name"),
            rs.getObject("purchase_order_id", Long.class),
            rs.getLong("total_amount"),
            rs.getInt("item_count"),
            rs.getString("memo"),
            rs.getObject("received_at", LocalDateTime.class),
            rs.getObject("created_at", LocalDateTime.class));

    private static final RowMapper<InboundItemRow> ITEM_MAPPER = (rs, rowNum) -> new InboundItemRow(
            rs.getLong("inbound_item_id"),
            rs.getLong("ingredient_id"),
            rs.getString("name"),
            rs.getString("unit"),
            rs.getLong("quantity"),
            rs.getLong("amount"),
            rs.getObject("purchase_order_item_id", Long.class));

    // [목적] 입고 + 거래처 이름 (거래처 없이 산 것도 나오게 LEFT JOIN) + 품목 수
    private String selectJoined(){
        return "SELECT b.inbound_id, b.supplier_id, p.name AS supplier_name, b.purchase_order_id, b.total_amount, b.memo,"
                + " b.received_at, b.created_at,"
                + " (SELECT COUNT(*) FROM " + TenantContext.table("inbound_item") + " t WHERE t.inbound_id = b.inbound_id) AS item_count"
                + " FROM " + TenantContext.table("inbound") + " b"
                + " LEFT JOIN " + TenantContext.table("supplier") + " p ON p.supplier_id = b.supplier_id";
    }

    public Long save(Long supplierId, Long purchaseOrderId, long totalAmount, String memo, LocalDateTime receivedAt){
        String sql = "INSERT INTO " + TenantContext.table("inbound")
                + " (supplier_id, purchase_order_id, total_amount, memo, received_at) VALUES (?, ?, ?, ?, ?)";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql).params(supplierId, purchaseOrderId, totalAmount, memo, receivedAt).update(keyHolder, "inbound_id");
        return keyHolder.getKey().longValue();
    }

    public void saveItem(Long inboundId, Long ingredientId, long quantity, long amount, Long purchaseOrderItemId){
        String sql = "INSERT INTO " + TenantContext.table("inbound_item")
                + " (inbound_id, ingredient_id, quantity, amount, purchase_order_item_id) VALUES (?, ?, ?, ?, ?)";
        jdbcClient.sql(sql).params(inboundId, ingredientId, quantity, amount, purchaseOrderItemId).update();
    }

    public Optional<InboundRow> findById(Long inboundId){
        String sql = selectJoined() + " WHERE b.inbound_id = ?";
        return jdbcClient.sql(sql).param(inboundId).query(ROW_MAPPER).optional();
    }

    // [목적] 품목들 (삭제된 재료도 이름과 함께)
    public List<InboundItemRow> findItems(Long inboundId){
        String sql = "SELECT t.inbound_item_id, t.ingredient_id, i.name, i.unit, t.quantity, t.amount, t.purchase_order_item_id"
                + " FROM " + TenantContext.table("inbound_item") + " t"
                + " JOIN " + TenantContext.table("ingredient") + " i ON i.ingredient_id = t.ingredient_id"
                + " WHERE t.inbound_id = ? ORDER BY t.inbound_item_id";
        return jdbcClient.sql(sql).param(inboundId).query(ITEM_MAPPER).list();
    }

    // [목적] 이 발주서로 받은 입고들 (발주서 상세에서 "언제 얼마나 받았나")
    public List<InboundRow> findByPurchaseOrder(Long purchaseOrderId){
        String sql = selectJoined() + " WHERE b.purchase_order_id = ? ORDER BY b.inbound_id";
        return jdbcClient.sql(sql).param(purchaseOrderId).query(ROW_MAPPER).list();
    }

    // [목적] 입고 목록 (최신 기록순, 커서 페이징). 원장 조회와 같은 방식
    public List<InboundRow> search(InboundSearch s){
        StringBuilder sql = new StringBuilder(selectJoined()).append(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();

        if (s.supplierId() != null){
            sql.append(" AND b.supplier_id = ?");
            params.add(s.supplierId());
        }
        if (s.fromInclusive() != null){
            sql.append(" AND b.received_at >= ?");
            params.add(s.fromInclusive());
        }
        if (s.toExclusive() != null){
            sql.append(" AND b.received_at < ?");
            params.add(s.toExclusive());
        }
        if (s.before() != null){
            sql.append(" AND b.inbound_id < ?");
            params.add(s.before());
        }

        sql.append(" ORDER BY b.inbound_id DESC LIMIT ?");
        params.add(s.limit());

        return jdbcClient.sql(sql.toString()).params(params).query(ROW_MAPPER).list();
    }
}
