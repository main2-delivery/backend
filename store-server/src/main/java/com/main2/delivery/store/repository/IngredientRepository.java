package com.main2.delivery.store.repository;

import java.util.List;
import java.util.Optional;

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
                    + " WHERE deleted_at IS NULL"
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

    // [목적] 재료 하나 (수정 후 응답용). 삭제된 재료는 없는 것으로 봄
    public Optional<IngredientRow> findById(Long ingredientId){
        String sql = "SELECT ingredient_id, name, unit, stock, safety_stock FROM "
                    + TenantContext.table("ingredient")
                    + " WHERE ingredient_id = ? AND deleted_at IS NULL";

        return jdbcClient.sql(sql).param(ingredientId).query(IngredientRow.class).optional();
    }

    // [목적] 안전 재고 미만 재료 (부족 목록). 모자란 비율이 큰 것부터 보이도록 정렬
    public List<IngredientRow> findLowStock(){
        String sql = "SELECT ingredient_id, name, unit, stock, safety_stock FROM "
                    + TenantContext.table("ingredient")
                    + " WHERE deleted_at IS NULL AND stock < safety_stock"
                    + " ORDER BY stock / safety_stock, name";

        return jdbcClient.sql(sql).query(IngredientRow.class).list();
    }

    // [목적] 이름 안전 재고 수정. 바뀐 행 수를 돌려줌 (0이면 없는 재료 또는 이미 삭제됨)
    public int update(Long ingredientId, String name, Long safetyStock){
        String sql = "UPDATE " + TenantContext.table("ingredient")
                + " SET name = ?, safety_stock = ? WHERE ingredient_id = ? AND deleted_at IS NULL";
        
        return jdbcClient.sql(sql).params(name, safetyStock, ingredientId).update();
    }

    // [목적] 삭제 표시. 행은 남기고 deleted_at만 채움 (이력, 레시피가 가리키는 재료 보존)
    public int softDelete(Long ingredientId){
        String sql = "UPDATE " + TenantContext.table("ingredient")
                    + " SET deleted_at = NOW() WHERE ingredient_id = ? AND deleted_at IS NULL";
        
        return jdbcClient.sql(sql).param(ingredientId).update();
    }
}
