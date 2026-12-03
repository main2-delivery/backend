package com.main2.delivery.store.repository;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository 
@RequiredArgsConstructor 
public class IngredientRepository {
    private final JdbcClient jdbcClient;

    // [목적] 재료 목록 이름순
    public List<IngredientRow> findAll(){
        String sql = "SELECT ingredient_id, name, unit, stock, safety_stock FROM "
                    + TenantContext.table("ingredient")
                    + " ORDER BY name";
        return jdbcClient.sql(sql)
                .query(IngredientRow.class)
                .list();
    }

    // [목적] 재료 등록 후 DB가 만든 번호를 돌려줌
    // 이름이 겹치면 MySQL 1062 -> 스프링이 DuplicateKeyException 으로 바꿔 던짐 (서비스에서 409로)
    public Long save(String name, String unit, Long stock, Long safetyStock){
        String sql = "INSERT INTO " + TenantContext.table("ingredient")
                    + " (name, unit, stock, safety_stock) VALUES (?, ?, ?, ?)";
        
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql)
                    .params(name, unit, stock, safetyStock)
                    .update(keyHolder, "ingredient_id");
        
        return keyHolder.getKey().longValue();
    }
}
