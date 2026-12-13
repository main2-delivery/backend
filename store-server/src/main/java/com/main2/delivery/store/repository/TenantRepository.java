package com.main2.delivery.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository 
@RequiredArgsConstructor 
public class TenantRepository {
    
    private final JdbcClient jdbcClient;

    // [가입]
    public boolean existsByStoreId(Long storeId){
        return jdbcClient.sql("SELECT COUNT(*) FROM tenant WHERE store_id = ?")
                .param(storeId)
                .query(Long.class)
                .single() > 0;
    }

    // [가입]
    public void save(Long storeId, Long ownerId, String schemaName, String status){
        jdbcClient.sql("INSERT INTO tenant (store_id, owner_id, schema_name, status) VALUES (?, ?, ?, ?)")
            .params(storeId, ownerId, schemaName, status)
            .update();
    }


    public Optional<TenantRow> findByStoreId(Long storeId){
        return jdbcClient.sql("SELECT store_id, owner_id, schema_name, status FROM tenant WHERE store_id = ?")
                .param(storeId)
                .query(TenantRow.class)
                .optional();
    }

    // 서버 시작시 마이그레이션할 매장 목록
    public List<TenantRow> findAllActive(){
        return jdbcClient.sql("SELECT store_id, owner_id, schema_name, status FROM tenant WHERE status = 'ACTIVE' ORDER BY store_id")
                .query(TenantRow.class)
                .list();
    }
}
