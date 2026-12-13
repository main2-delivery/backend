package com.main2.delivery.store.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.service.purchaseorder.PurchaseOrderStatus;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PurchaseOrderRepository {
    private final JdbcClient jdbcClient;

    private static final RowMapper<PurchaseOrderRow> ROW_MAPPER = (rs, rowNum) -> new PurchaseOrderRow(
            rs.getLong("purchase_order_id"),
            rs.getLong("supplier_id"),
            rs.getString("supplier_name"),
            PurchaseOrderStatus.valueOf(rs.getString("status")),
            rs.getObject("expected_date", LocalDate.class),
            rs.getString("memo"),
            rs.getLong("total_amount"),
            rs.getInt("item_count"),
            rs.getObject("created_at", LocalDateTime.class),
            rs.getObject("confirmed_at", LocalDateTime.class),
            rs.getObject("cancelled_at", LocalDateTime.class));

    private static final RowMapper<PurchaseOrderItemRow> ITEM_MAPPER = (rs, rowNum) -> new PurchaseOrderItemRow(
            rs.getLong("purchase_order_item_id"),
            rs.getLong("ingredient_id"),
            rs.getString("name"),
            rs.getString("unit"),
            rs.getString("pack_name"),
            rs.getLong("pack_qty"),
            rs.getLong("pack_price"),
            rs.getLong("pack_count"),
            rs.getLong("ordered_qty"),
            rs.getLong("received_qty"));

    // [목적] 발주서 + 거래처 이름 (삭제된 거래처도) + 품목 수
    private String selectJoined(){
        return "SELECT o.purchase_order_id, o.supplier_id, p.name AS supplier_name, o.status, o.expected_date, o.memo,"
                + " o.total_amount, o.created_at, o.confirmed_at, o.cancelled_at,"
                + " (SELECT COUNT(*) FROM " + TenantContext.table("purchase_order_item") + " t WHERE t.purchase_order_id = o.purchase_order_id) AS item_count"
                + " FROM " + TenantContext.table("purchase_order") + " o"
                + " JOIN " + TenantContext.table("supplier") + " p ON p.supplier_id = o.supplier_id";
    }

    public Long save(Long supplierId, LocalDate expectedDate, String memo, long totalAmount){
        String sql = "INSERT INTO " + TenantContext.table("purchase_order")
                + " (supplier_id, status, expected_date, memo, total_amount) VALUES (?, ?, ?, ?, ?)";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql).params(supplierId, PurchaseOrderStatus.DRAFT.name(), expectedDate, memo, totalAmount)
                .update(keyHolder, "purchase_order_id");
        return keyHolder.getKey().longValue();
    }

    public void saveItem(Long purchaseOrderId, PurchaseOrderItemEntry item){
        String sql = "INSERT INTO " + TenantContext.table("purchase_order_item")
                + " (purchase_order_id, ingredient_id, pack_name, pack_qty, pack_price, pack_count, ordered_qty)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?)";
        jdbcClient.sql(sql).params(purchaseOrderId, item.ingredientId(), item.packName(), item.packQty(),
                item.packPrice(), item.packCount(), item.orderedQty()).update();
    }

    public Optional<PurchaseOrderRow> findById(Long purchaseOrderId){
        String sql = selectJoined() + " WHERE o.purchase_order_id = ?";
        return jdbcClient.sql(sql).param(purchaseOrderId).query(ROW_MAPPER).optional();
    }

    // [목적] 상태를 바꾸는 작업(수정·확정·취소·입고)은 먼저 발주서 행을 잠가서 한 줄로 세움
    //        (예: 취소와 입고가 동시에 와도 하나가 끝난 뒤 바뀐 상태를 보고 판단)
    public Optional<PurchaseOrderStatus> findStatusForUpdate(Long purchaseOrderId){
        String sql = "SELECT status FROM " + TenantContext.table("purchase_order")
                + " WHERE purchase_order_id = ? FOR UPDATE";
        return jdbcClient.sql(sql).param(purchaseOrderId).query(String.class).optional()
                .map(PurchaseOrderStatus::valueOf);
    }

    public List<PurchaseOrderItemRow> findItems(Long purchaseOrderId){
        String sql = "SELECT t.purchase_order_item_id, t.ingredient_id, i.name, i.unit, t.pack_name, t.pack_qty,"
                + " t.pack_price, t.pack_count, t.ordered_qty, t.received_qty"
                + " FROM " + TenantContext.table("purchase_order_item") + " t"
                + " JOIN " + TenantContext.table("ingredient") + " i ON i.ingredient_id = t.ingredient_id"
                + " WHERE t.purchase_order_id = ? ORDER BY t.purchase_order_item_id";
        return jdbcClient.sql(sql).param(purchaseOrderId).query(ITEM_MAPPER).list();
    }

    // [목적] 초안 수정: 날짜·메모·합계
    public void updateDraft(Long purchaseOrderId, LocalDate expectedDate, String memo, long totalAmount){
        String sql = "UPDATE " + TenantContext.table("purchase_order")
                + " SET expected_date = ?, memo = ?, total_amount = ? WHERE purchase_order_id = ?";
        jdbcClient.sql(sql).params(expectedDate, memo, totalAmount, purchaseOrderId).update();
    }

    // [목적] 초안 수정: 품목 전체 교체 (지우고 다시 넣음). 초안은 입고가 없어서 가리키는 기록이 없음
    public void deleteItems(Long purchaseOrderId){
        String sql = "DELETE FROM " + TenantContext.table("purchase_order_item") + " WHERE purchase_order_id = ?";
        jdbcClient.sql(sql).param(purchaseOrderId).update();
    }

    public void confirm(Long purchaseOrderId){
        String sql = "UPDATE " + TenantContext.table("purchase_order")
                + " SET status = ?, confirmed_at = NOW() WHERE purchase_order_id = ?";
        jdbcClient.sql(sql).params(PurchaseOrderStatus.CONFIRMED.name(), purchaseOrderId).update();
    }

    public void cancel(Long purchaseOrderId){
        String sql = "UPDATE " + TenantContext.table("purchase_order")
                + " SET status = ?, cancelled_at = NOW() WHERE purchase_order_id = ?";
        jdbcClient.sql(sql).params(PurchaseOrderStatus.CANCELLED.name(), purchaseOrderId).update();
    }

    public void updateStatus(Long purchaseOrderId, PurchaseOrderStatus status){
        String sql = "UPDATE " + TenantContext.table("purchase_order") + " SET status = ? WHERE purchase_order_id = ?";
        jdbcClient.sql(sql).params(status.name(), purchaseOrderId).update();
    }

    // [목적] 입고분만큼 받은 양 늘리기
    public void addReceivedQty(Long purchaseOrderItemId, long quantity){
        String sql = "UPDATE " + TenantContext.table("purchase_order_item")
                + " SET received_qty = received_qty + ? WHERE purchase_order_item_id = ?";
        jdbcClient.sql(sql).params(quantity, purchaseOrderItemId).update();
    }

    // [목적] 발주서 목록 (최신순, 커서 페이징)
    public List<PurchaseOrderRow> search(PurchaseOrderSearch s){
        StringBuilder sql = new StringBuilder(selectJoined()).append(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();

        if (s.status() != null){
            sql.append(" AND o.status = ?");
            params.add(s.status().name());
        }
        if (s.supplierId() != null){
            sql.append(" AND o.supplier_id = ?");
            params.add(s.supplierId());
        }
        if (s.before() != null){
            sql.append(" AND o.purchase_order_id < ?");
            params.add(s.before());
        }

        sql.append(" ORDER BY o.purchase_order_id DESC LIMIT ?");
        params.add(s.limit());

        return jdbcClient.sql(sql.toString()).params(params).query(ROW_MAPPER).list();
    }
}
