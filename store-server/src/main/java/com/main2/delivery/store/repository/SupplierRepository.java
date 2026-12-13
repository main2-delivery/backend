package com.main2.delivery.store.repository;

import java.time.LocalDateTime;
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
public class SupplierRepository {
    private final JdbcClient jdbcClient;

    private static final String COLUMNS = "supplier_id, name, phone, manager_name, memo, created_at";

    private static final RowMapper<SupplierRow> ROW_MAPPER = (rs, rowNum) -> new SupplierRow(
            rs.getLong("supplier_id"),
            rs.getString("name"),
            rs.getString("phone"),
            rs.getString("manager_name"),
            rs.getString("memo"),
            rs.getObject("created_at", LocalDateTime.class));

    // [목적] 거래처 등록. 사용 중인 거래처와 이름이 겹치면 DuplicateKeyException (서비스에서 409)
    public Long save(String name, String phone, String managerName, String memo){
        String sql = "INSERT INTO " + TenantContext.table("supplier")
                + " (name, phone, manager_name, memo) VALUES (?, ?, ?, ?)";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(sql).params(name, phone, managerName, memo).update(keyHolder, "supplier_id");
        return keyHolder.getKey().longValue();
    }

    // [목적] 사용 중인 거래처 목록 (이름순)
    public List<SupplierRow> findAll(){
        String sql = "SELECT " + COLUMNS + " FROM " + TenantContext.table("supplier")
                + " WHERE deleted_at IS NULL ORDER BY name";
        return jdbcClient.sql(sql).query(ROW_MAPPER).list();
    }

    // [목적] 거래처 하나. 삭제된 거래처는 없는 것으로 봄
    public Optional<SupplierRow> findById(Long supplierId){
        String sql = "SELECT " + COLUMNS + " FROM " + TenantContext.table("supplier")
                + " WHERE supplier_id = ? AND deleted_at IS NULL";
        return jdbcClient.sql(sql).param(supplierId).query(ROW_MAPPER).optional();
    }

    // [목적] 연결 추가·발주서 작성 중에 거래처가 삭제되지 않도록 공유 잠금으로 확인
    //        (삭제 중이면 끝날 때까지 기다린 뒤 "삭제됨"을 보게 됨)
    public boolean existsForShare(Long supplierId){
        String sql = "SELECT supplier_id FROM " + TenantContext.table("supplier")
                + " WHERE supplier_id = ? AND deleted_at IS NULL FOR SHARE";
        return jdbcClient.sql(sql).param(supplierId).query(Long.class).optional().isPresent();
    }

    // [목적] 거래처 수정 (전체 교체). 바뀐 행 수 0 이면 없거나 삭제된 거래처
    public int update(Long supplierId, String name, String phone, String managerName, String memo){
        String sql = "UPDATE " + TenantContext.table("supplier")
                + " SET name = ?, phone = ?, manager_name = ?, memo = ?"
                + " WHERE supplier_id = ? AND deleted_at IS NULL";
        return jdbcClient.sql(sql).params(name, phone, managerName, memo, supplierId).update();
    }

    // [목적] 삭제 표시. 행은 남겨서 발주서·입고 기록이 이름을 계속 보여 줄 수 있게
    public int softDelete(Long supplierId){
        String sql = "UPDATE " + TenantContext.table("supplier")
                + " SET deleted_at = NOW() WHERE supplier_id = ? AND deleted_at IS NULL";
        return jdbcClient.sql(sql).param(supplierId).update();
    }
}
