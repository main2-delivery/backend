package com.main2.delivery.store.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository 
@RequiredArgsConstructor 
public class TenantRepository {
    
    private final JdbcClient jdbcClient;

    public boolean existsByStoreId(Long storeId){
        return jdbcClient.sql("SELECT COUNT(*) FROM tenant WHERE store_id = ?")
                .param(storeId)
                .query(Long.class)
                .single() > 0;
    }

    public void save(Long storeId, Long ownerId, String schemaName, String status){
        jdbcClient.sql("INSERT INTO tenant (store_id, owner_id, schema_name, status) VALUES (?, ?, ?, ?)")
            .params(storeId, ownerId, schemaName, status)
            .update();
    }

}
