package com.main2.delivery.store.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
public class IngredientRepository {
    private final JdbcClient jdbcClient;

    // [목적] 모든 매장에 있는 고정 칸
    private static final String BASE_COLUMNS = "ingredient_id, name, unit, stock, safety_stock";
    // [목적] 고정 칸 -> 이 매장의 항목 칸(cf_번호)을 붙인 SELECT 목록
    // 칸 이름은 서버가 번호로만 만든 것이라 SQL에 붙여도 안전
    private String selectColumns(List<CustomColumnRow> columns){
        StringBuilder sb = new StringBuilder(BASE_COLUMNS);
        for(CustomColumnRow column : columns){
            sb.append(",`").append(CustomColumnRow.columnName(column.customColumnId())).append('`');
        }
        return sb.toString();
    }

    // [목적] 매장마다 칸 수가 달라서 고정 record로 못 받음 -> 한 줄 씩 읽기
    private RowMapper<IngredientRow> rowMapper(List<CustomColumnRow> columns){
        return (rs, rowNum) -> {
            Map<Long, Object> customValues = new LinkedHashMap<>(); // 항목 순서 유지, null

            for(CustomColumnRow column : columns){
                customValues.put(column.customColumnId(), readValue(rs, column));
            }
            return new IngredientRow(
                    rs.getLong("ingredient_id"),
                    rs.getString("name"),
                    rs.getString("unit"),
                    rs.getLong("stock"),
                    rs.getLong("safety_stock"),
                    customValues);
        };
    }

    // [목적] 항목 타입에 맞게 값 꺼내기
    private Object readValue(ResultSet rs, CustomColumnRow column) throws SQLException{
        String name = CustomColumnRow.columnName(column.customColumnId());
        return switch (column.type()){
            case TEXT -> rs.getString(name);
            case NUMBER -> toPlainNumber(rs.getBigDecimal(name));
            case DATE -> rs.getObject(name, LocalDate.class);   // JSON에서 "2026-12-20"
        };
    }

    // [목적] DECIMAL(15, 3)의 1200.000 -> 1200, 0.500 -> 0.5
    // stripTrailingZeros 만 하면 1200 이 1.2E+3 이 됨 → 문자열로 펼쳐서 다시 만듦
    private BigDecimal toPlainNumber(BigDecimal value){
        if(value == null){
            return null;
        }
        return new BigDecimal(value.stripTrailingZeros().toPlainString());
    }

    // [목적] 재료 목록 이름순
    public List<IngredientRow> findAll(List<CustomColumnRow> columns){
        String sql = "SELECT " + selectColumns(columns) + " FROM "
                    + TenantContext.table("ingredient")
                    + " WHERE deleted_at IS NULL"
                    + " ORDER BY name";
        return jdbcClient.sql(sql)
                .query(rowMapper(columns))
                .list();
    }

    // [목적] 재료 등록 후 DB가 만든 번호를 돌려줌
    // 이름이 겹치면 MySQL 1062 -> 스프링이 DuplicateKeyException 으로 바꿔 던짐 (서비스에서 409로)
    public Long save(String name, String unit, Long stock, Long safetyStock, Map<String, Object> customValues){

        StringBuilder columns = new StringBuilder("name, unit, stock, safety_stock");
        StringBuilder marks = new StringBuilder("?, ?, ?, ?");
        List<Object> params = new ArrayList<>(List.of(name, unit, stock, safetyStock));

        for (Map.Entry<String, Object> entry : customValues.entrySet()){
            columns.append(", `").append(entry.getKey()).append("`"); // 칸이름은 cf_번호
            marks.append(", ?");
            params.add(entry.getValue());
        }


        String sql = "INSERT INTO " + TenantContext.table("ingredient")
                    + " (" + columns +  " ) VALUES (" + marks + ")";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql)
                    .params(params)
                    .update(keyHolder, "ingredient_id");
        
        return keyHolder.getKey().longValue();
    }

    // [목적] 재료 하나 (수정 후 응답용). 삭제된 재료는 없는 것으로 봄
    public Optional<IngredientRow> findById(Long ingredientId, List<CustomColumnRow> columns){
        String sql = "SELECT " + selectColumns(columns) + " FROM "
                    + TenantContext.table("ingredient")
                    + " WHERE ingredient_id = ? AND deleted_at IS NULL";

        return jdbcClient.sql(sql).param(ingredientId).query(rowMapper(columns)).optional();
    }

    // [목적] 안전 재고 미만 재료 (부족 목록). 모자란 비율이 큰 것부터 보이도록 정렬
    public List<IngredientRow> findLowStock(List<CustomColumnRow> columns){
        String sql = "SELECT " + selectColumns(columns) + " FROM "
                    + TenantContext.table("ingredient")
                    + " WHERE deleted_at IS NULL AND stock < safety_stock"
                    + " ORDER BY stock / safety_stock, name";

        return jdbcClient.sql(sql).query(rowMapper(columns)).list();
    }

    // [목적] 이름 안전 재고 수정. 바뀐 행 수를 돌려줌 (0이면 없는 재료 또는 이미 삭제됨)
    public int update(Long ingredientId, String name, Long safetyStock, Map<String ,Object> customValues){
        
        StringBuilder sets = new StringBuilder("name = ?, safety_stock = ?");
        List<Object> params = new ArrayList<>(List.of(name, safetyStock));

        for (Map.Entry<String, Object> entry: customValues.entrySet()){
            sets.append(", `").append(entry.getKey()).append("` = ?");
            params.add(entry.getValue());
        }
        params.add(ingredientId);

        String sql = "UPDATE " + TenantContext.table("ingredient")
                + " SET " + sets + " WHERE ingredient_id = ? AND deleted_at IS NULL";
        
        return jdbcClient.sql(sql).params(params).update();
    }

    // [목적] 삭제 표시. 행은 남기고 deleted_at만 채움 (이력, 레시피가 가리키는 재료 보존)
    public int softDelete(Long ingredientId){
        String sql = "UPDATE " + TenantContext.table("ingredient")
                    + " SET deleted_at = NOW() WHERE ingredient_id = ? AND deleted_at IS NULL";
        
        return jdbcClient.sql(sql).param(ingredientId).update();
    }

    // [목적] 레시피 저장용 : 이 재료들 중 삭제 안 된 것 개수를 세면서 공유 장금 (FOR SHARE)
    // 커밋 전까지 다른 요청이 이 재료들을 삭제(UPDATE)하지 못하고 기다림 -> 레시피가 삭제된 재료들 가리키는 일 없음
    public int countActiveForShare(List<Long> ingredientIds){
        String sql = "SELECT COUNT(*) FROM " + TenantContext.table("ingredient")
                    + " WHERE ingredient_id IN (:ids) AND deleted_at is NULL FOR SHARE";
        
        return jdbcClient.sql(sql).param("ids", ingredientIds).query(Integer.class).single();
    }

    // [목적] 조정용: 현재 수량을 읽으면서 이 재료 행을 잠금 (커밋까지 다른 요청은 이 재료를 못 바꾸고 기다림)
    // 삭제된 재료는 없는 것으로 봄
    public Optional<Long> findStockForUpdate(Long ingredientId){
        String sql = "SELECT stock FROM " + TenantContext.table("ingredient")
                    + " WHERE ingredient_id = ? AND deleted_at IS NULL FOR UPDATE";

        return jdbcClient.sql(sql).param(ingredientId).query(Long.class).optional();
    }

    // [목적] 재고와 안전재고를 함께 읽으면서 잠금. 안전재고 밑으로 "떨어지는 순간"을 판단할 때 (자동 발주 트리거, DUDU-42)
    public record StockLevel(long stock, long safetyStock) {
        // 이 변화로 안전재고 위(같음 포함)에서 밑으로 내려갔나. 안전재고 0 이하면 트리거 없음
        public static boolean crossedBelow(long before, long after, long safetyStock){
            return safetyStock > 0 && before >= safetyStock && after < safetyStock;
        }
    }

    public Optional<StockLevel> findLevelForUpdate(Long ingredientId){
        String sql = "SELECT stock, safety_stock FROM " + TenantContext.table("ingredient")
                    + " WHERE ingredient_id = ? AND deleted_at IS NULL FOR UPDATE";

        return jdbcClient.sql(sql).param(ingredientId)
                .query((rs, n) -> new StockLevel(rs.getLong("stock"), rs.getLong("safety_stock"))).optional();
    }

    // [목적] 수량을 정해진 값으로. 원장 기록과 같은 트랜잭션 안에서만 부른다.
    public void updateStock(Long ingredientId, long stock){
        String sql = "UPDATE " + TenantContext.table("ingredient")
                    + " SET stock = ? WHERE ingredient_id = ?";

        jdbcClient.sql(sql).params(stock, ingredientId).update();
    }

    // [목적] 입고·차감처럼 변화량을 받는 작업: 읽지 않고 DB 안에서 바로 더함 (원자적 UPDATE)
    //        이 행은 커밋까지 잠기므로, 바로 이어서 findStockForUpdate 로 바뀐 수량을 읽을 수 있음
    //        바뀐 행 수 0 이면 없거나 삭제된 재료
    public int addStock(Long ingredientId, long delta){
        String sql = "UPDATE " + TenantContext.table("ingredient")
                    + " SET stock = stock + ? WHERE ingredient_id = ? AND deleted_at IS NULL";

        return jdbcClient.sql(sql).params(delta, ingredientId).update();
    }
}
