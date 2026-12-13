package com.main2.delivery.store.repository;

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
public class IngredientSupplierRepository {
    private final JdbcClient jdbcClient;

    private static final RowMapper<IngredientSupplierRow> ROW_MAPPER = (rs, rowNum) -> new IngredientSupplierRow(
            rs.getLong("ingredient_supplier_id"),
            rs.getLong("ingredient_id"),
            rs.getString("ingredient_name"),
            rs.getString("unit"),
            rs.getLong("supplier_id"),
            rs.getString("supplier_name"),
            rs.getString("pack_name"),
            rs.getLong("pack_qty"),
            rs.getLong("pack_price"),
            rs.getBoolean("is_default"));

    // [목적] 연결 + 재료·거래처 이름 (JOIN). 조건은 호출하는 쪽에서 붙임
    private String selectJoined(){
        return "SELECT s.ingredient_supplier_id, s.ingredient_id, i.name AS ingredient_name, i.unit,"
                + " s.supplier_id, p.name AS supplier_name, s.pack_name, s.pack_qty, s.pack_price, s.is_default"
                + " FROM " + TenantContext.table("ingredient_supplier") + " s"
                + " JOIN " + TenantContext.table("ingredient") + " i ON i.ingredient_id = s.ingredient_id"
                + " JOIN " + TenantContext.table("supplier") + " p ON p.supplier_id = s.supplier_id";
    }

    // [목적] 연결 추가. 같은 재료+거래처가 이미 있으면 DuplicateKeyException (서비스에서 409)
    public Long save(Long ingredientId, Long supplierId, String packName, long packQty, long packPrice, boolean isDefault){
        String sql = "INSERT INTO " + TenantContext.table("ingredient_supplier")
                + " (ingredient_id, supplier_id, pack_name, pack_qty, pack_price, is_default)"
                + " VALUES (?, ?, ?, ?, ?, ?)";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql).params(ingredientId, supplierId, packName, packQty, packPrice, isDefault)
                .update(keyHolder, "ingredient_supplier_id");
        return keyHolder.getKey().longValue();
    }

    public Optional<IngredientSupplierRow> findById(Long ingredientSupplierId){
        String sql = selectJoined() + " WHERE s.ingredient_supplier_id = ?";
        return jdbcClient.sql(sql).param(ingredientSupplierId).query(ROW_MAPPER).optional();
    }

    // [목적] 이 재료를 파는 거래처들. 기본 거래처가 맨 위
    public List<IngredientSupplierRow> findByIngredient(Long ingredientId){
        String sql = selectJoined() + " WHERE s.ingredient_id = ? ORDER BY s.is_default DESC, p.name";
        return jdbcClient.sql(sql).param(ingredientId).query(ROW_MAPPER).list();
    }

    // [목적] 이 거래처에서 사는 재료들 (삭제된 재료는 뺌)
    public List<IngredientSupplierRow> findBySupplier(Long supplierId){
        String sql = selectJoined() + " WHERE s.supplier_id = ? AND i.deleted_at IS NULL ORDER BY i.name";
        return jdbcClient.sql(sql).param(supplierId).query(ROW_MAPPER).list();
    }

    // [목적] 발주서 품목: 이 재료를 이 거래처에서 사는 조건 (포장·가격). 삭제된 재료는 발주할 수 없으므로 뺌
    public Optional<IngredientSupplierRow> findByIngredientAndSupplier(Long ingredientId, Long supplierId){
        String sql = selectJoined() + " WHERE s.ingredient_id = ? AND s.supplier_id = ? AND i.deleted_at IS NULL";
        return jdbcClient.sql(sql).params(ingredientId, supplierId).query(ROW_MAPPER).optional();
    }

    public int countByIngredient(Long ingredientId){
        String sql = "SELECT COUNT(*) FROM " + TenantContext.table("ingredient_supplier") + " WHERE ingredient_id = ?";
        return jdbcClient.sql(sql).param(ingredientId).query(Integer.class).single();
    }

    // [목적] 포장·가격 수정 (가격은 덮어씀)
    public int update(Long ingredientSupplierId, String packName, long packQty, long packPrice){
        String sql = "UPDATE " + TenantContext.table("ingredient_supplier")
                + " SET pack_name = ?, pack_qty = ?, pack_price = ? WHERE ingredient_supplier_id = ?";
        return jdbcClient.sql(sql).params(packName, packQty, packPrice, ingredientSupplierId).update();
    }

    // [목적] 기본 바꾸기 1단계: 이 재료의 기존 기본을 해제 (default_key UNIQUE 때문에 먼저 꺼야 함)
    public void clearDefault(Long ingredientId){
        String sql = "UPDATE " + TenantContext.table("ingredient_supplier")
                + " SET is_default = 0 WHERE ingredient_id = ? AND is_default = 1";
        jdbcClient.sql(sql).param(ingredientId).update();
    }

    // [목적] 기본 바꾸기 2단계: 이 연결을 기본으로
    public void markDefault(Long ingredientSupplierId){
        String sql = "UPDATE " + TenantContext.table("ingredient_supplier")
                + " SET is_default = 1 WHERE ingredient_supplier_id = ?";
        jdbcClient.sql(sql).param(ingredientSupplierId).update();
    }

    public int delete(Long ingredientSupplierId){
        String sql = "DELETE FROM " + TenantContext.table("ingredient_supplier") + " WHERE ingredient_supplier_id = ?";
        return jdbcClient.sql(sql).param(ingredientSupplierId).update();
    }

    // [목적] 거래처 삭제 시 그 거래처의 연결을 모두 지움 (발주서 품목은 당시 값을 복사해 둬서 영향 없음)
    public void deleteBySupplier(Long supplierId){
        String sql = "DELETE FROM " + TenantContext.table("ingredient_supplier") + " WHERE supplier_id = ?";
        jdbcClient.sql(sql).param(supplierId).update();
    }
}
