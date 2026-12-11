package com.main2.delivery.store.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository 
@RequiredArgsConstructor 
public class StockLedgerRepository {
    
    private final JdbcClient jdbcClient;

    // [목적] 원장 한 줄 추가. 원장은 추가만 한다. (수정, 삭제 메서드를 만들지 않음)
    public void insert(StockLedgerEntry entry){
        String sql = "INSERT INTO " + TenantContext.table("stock_ledger")
                + " (ingredient_id, type, delta, stock_after, reason, inbound_id, order_id)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?)";

        jdbcClient.sql(sql).params(entry.ingredientId(), entry.type().name(), entry.delta(), entry.stockAfter(), 
        entry.reason() == null ? null : entry.reason().name(),
        entry.inboundId(), entry.orderId()).update();
    }

}
