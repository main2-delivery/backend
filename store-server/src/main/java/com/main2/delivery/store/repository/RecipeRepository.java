package com.main2.delivery.store.repository;

import java.util.List;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RecipeRepository {
    
    private final JdbcClient jdbcClient;

    private static final RowMapper<RecipeItemRow> ROW_MAPPER = (rs, rowNum) -> new 
    RecipeItemRow(
        rs.getLong("ingredient_id"), 
        rs.getString("name"), 
        rs.getString("unit"), 
        rs.getLong("quantity"));


    // [목적] 메뉴 하나의 레시피 (재료 이름 단위를 붙여서, 재료 이름순)
    public List<RecipeItemRow> findByMenuId(Long menuId){
        String sql = "SELECT r.ingredient_id, i.name, i.unit, r.quantity"
                + " FROM " + TenantContext.table("recipe_item") + " r"
                + " JOIN " + TenantContext.table("ingredient") + " i ON i.ingredient_id = r.ingredient_id"
                + " WHERE r.menu_id = ?"
                + " ORDER BY i.name";
        
        return jdbcClient.sql(sql).param(menuId).query(ROW_MAPPER).list();
    }

    // [목적] 통째로 바꾸기 1: 메뉴의 줄을 전부 지움
    public void deleteByMenuId(Long menuId){
        String sql = "DELETE FROM " + TenantContext.table("recipe_item") + " WHERE menu_id = ?";

        jdbcClient.sql(sql).param(menuId).update();
    }

    // [목적] 통째로 바꾸기 2: 한 줄 넣기
    public void insert(Long menuId, Long ingredientId, Long quantity){
        String sql = "INSERT INTO " + TenantContext.table("recipe_item")
                + " (menu_id, ingredient_id, quantity) VALUES (?, ?, ?)";

        jdbcClient.sql(sql).params(menuId, ingredientId, quantity).update();
    }

    // [목적] 이 재료를 레시피에 쓰는 "삭제 안 된" 메뉴 이름들 (재료 삭제를 막을 때 안내용)
    // 삭제된 메뉴의 레시피는 기록으로만 남아 있으므로 막지 않음
    public List<String> findActiveMenuNamesUsing(Long ingredientId){
        String sql = "SELECT m.name"
                + " FROM " + TenantContext.table("recipe_item") + " r"
                + " JOIN " + TenantContext.table("menu") + " m ON m.menu_id = r.menu_id"
                + " WHERE r.ingredient_id = ? AND m.deleted_at is NULL"
                + " ORDER BY m.menu_id";

        return jdbcClient.sql(sql).param(ingredientId).query(String.class).list();
    }

    // [목적] 실사 보정용: 이 재료를 쓰는 레시피 줄 전부 {menuId: 양} (삭제된 메뉴 포함, 과거 구간에 팔린 만큼 설명해야 함)
    public java.util.Map<Long, Long> findQuantitiesByIngredient(Long ingredientId){
        String sql = "SELECT menu_id, quantity FROM " + TenantContext.table("recipe_item") + " WHERE ingredient_id = ?";
        java.util.Map<Long, Long> out = new java.util.LinkedHashMap<>();
        jdbcClient.sql(sql).param(ingredientId)
                .query((rs, n) -> out.put(rs.getLong("menu_id"), rs.getLong("quantity"))).list();
        return out;
    }

    // [목적] 실사 보정 반영: 레시피 한 줄의 양만 바꿈. 지금 양이 expected 일 때만 (그사이 바뀌었으면 0줄)
    public int updateQuantityIf(Long menuId, Long ingredientId, Long expected, Long quantity){
        String sql = "UPDATE " + TenantContext.table("recipe_item")
                + " SET quantity = ? WHERE menu_id = ? AND ingredient_id = ? AND quantity = ?";
        return jdbcClient.sql(sql).params(quantity, menuId, ingredientId, expected).update();
    }

    // [목적] 주문 차감용: 여러 메뉴의 레시피 줄을 한 번에 (재료 이름은 필요 없음)
    //  삭제된 메뉴의 레시피도 포함 (접수 직전에 메뉴가 지워져도 만든 음식만큼은 빼야 함)
    public List<RecipeLine> findLinesByMenuIds(List<Long> menuIds){
        String sql = "SELECT menu_id, ingredient_id, quantity FROM " + TenantContext.table("recipe_item")
                + " WHERE menu_id IN (:ids)";
        return jdbcClient.sql(sql).param("ids", menuIds)
                .query((rs, rowNum) -> new RecipeLine(rs.getLong("menu_id"), rs.getLong("ingredient_id"), rs.getLong("quantity")))
                .list();
    }
}
