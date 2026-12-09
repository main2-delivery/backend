package com.main2.delivery.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.service.customcolumn.CustomColumnType;
import com.main2.delivery.store.service.customcolumn.CustomUnit;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository 
@RequiredArgsConstructor 
public class CustomColumnRepository {
    private final JdbcClient jdbcClient;

    public List<CustomColumnRow> findAll(){
        String sql = "SELECT custom_column_id, label, type, unit FROM "
                    + TenantContext.table("custom_column")
                    + " ORDER BY custom_column_id";
        return jdbcClient.sql(sql).query(CustomColumnRow.class).list();
    }

    public Optional<CustomColumnRow> findById(Long customColumnId){
        String sql = "SELECT custom_column_id, label, type, unit FROM "
                    + TenantContext.table("custom_column")
                    + " WHERE custom_column_id = ?";

        return jdbcClient.sql(sql).param(customColumnId).query(CustomColumnRow.class).optional();
    }

    public void restore(CustomColumnRow column){
        String sql = "INSERT INTO " + TenantContext.table("custom_column")
                    + " (custom_column_id, label, type, unit) VALUES (?, ?, ?, ?)";
        jdbcClient.sql(sql).params(column.customColumnId(), column.label(), column.type().name(), column.unit() == null ? null : column.unit().name()).update();
    }

    public long count(){
        String sql = "SELECT COUNT(*) FROM " 
                    + TenantContext.table("custom_column");
        
        return jdbcClient.sql(sql).query(Long.class).single();
    }

    public Long save(String label, CustomColumnType type, CustomUnit unit){
        String sql = "INSERT INTO " + TenantContext.table("custom_column")
                    + " (label, type, unit) VALUES (?, ?, ?)";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql)
                    .params(label, type.name(), unit == null ? null : unit.name())
                    .update(keyHolder, "custom_column_id");
        return keyHolder.getKey().longValue();
    }

    public int deleteById(Long customColumnId){
        String sql = "DELETE FROM " + TenantContext.table("custom_column")
                    + " WHERE custom_column_id = ?";
        return jdbcClient.sql(sql).param(customColumnId).update();
    }

    // ingredient 표에 실제 컬럼 추가. 컬럼 이름은 cf_숫자, 타입은 enum 의 고정 문자열만 들어감
    public void addColumn(String columnName, String sqlType){
        String sql = "ALTER TABLE " + TenantContext.table("ingredient")
                    + " ADD COLUMN `" + columnName + "` " + sqlType + " NULL";

        jdbcClient.sql(sql).update();
    }

    public void dropColumn(String columnName){
        String sql = "ALTER TABLE " + TenantContext.table("ingredient")
                    + " DROP COLUMN `" + columnName + "`";

        jdbcClient.sql(sql).update();
    }

}
