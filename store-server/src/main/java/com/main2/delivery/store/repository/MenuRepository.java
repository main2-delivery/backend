package com.main2.delivery.store.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MenuRepository {
    private final JdbcClient jdbcClient;

    private static final RowMapper<MenuRow> ROW_MAPPER = (rs, rowNum) -> new MenuRow(
            rs.getLong("menu_id"),
            rs.getString("name"),
            rs.getObject("price", Integer.class),
            rs.getInt("recipe_count"));

    // [목적] 메뉴 한 줄 덮어쓰기. 없으면 넣고, 있으면 "더 새로운 변경"일 때만 바꿈
    //  - new.* = 이번에 넣으려던 값, menu.* = 지금 저장된 값 (둘 다 occurred_at 이 있어서 앞에 꼭 붙여야 함)
    //  - occurred_at 은 비교에 쓰이므로 반드시 마지막에 바꿈 (MySQL 은 왼쪽부터 차례로 바꿈)
    //  - 같은 이벤트가 두 번 와도 같은 값으로 덮어쓰므로 결과가 같음
    public void upsert(Long menuId, String name, Integer price, boolean deleted, Instant occurredAt){
        LocalDateTime at = toUtc(occurredAt);
        String sql = "INSERT INTO " + TenantContext.table("menu")
                + " (menu_id, name, price, deleted_at, occurred_at) VALUES (?, ?, ?, ?, ?) AS new"
                + " ON DUPLICATE KEY UPDATE"
                + "   name        = IF(new.occurred_at >= menu.occurred_at, new.name, menu.name),"
                + "   price       = IF(new.occurred_at >= menu.occurred_at, new.price, menu.price),"
                + "   deleted_at  = IF(new.occurred_at >= menu.occurred_at, new.deleted_at, menu.deleted_at),"
                + "   occurred_at = GREATEST(new.occurred_at, menu.occurred_at)";
        jdbcClient.sql(sql)
                .params(menuId, name, price, deleted ? at : null, at)
                .update();
    }

    // [목적] 전체 복사 때 원본 목록에 없는 메뉴 = 그사이 삭제된 메뉴 → 삭제 표시
    //  syncedAt 보다 나중에 반영된 줄(복사 중에 도착한 새 이벤트)은 건드리지 않음
    public int markDeletedExcept(List<Long> aliveMenuIds, Instant syncedAt){
        LocalDateTime at = toUtc(syncedAt);
        String sql = "UPDATE " + TenantContext.table("menu")
                + " SET deleted_at = :at, occurred_at = :at"
                + " WHERE deleted_at IS NULL AND occurred_at < :at"
                + (aliveMenuIds.isEmpty() ? "" : " AND menu_id NOT IN (:ids)");
        JdbcClient.StatementSpec spec = jdbcClient.sql(sql).param("at", at);
        if (!aliveMenuIds.isEmpty()){
            spec = spec.param("ids", aliveMenuIds);
        }
        return spec.update();
    }

    // [목적] 레시피 화면용: 삭제 안 된 메뉴 (번호순 = 업주 서버 순서와 같음)
    public List<MenuRow> findAll(){
        String sql = "SELECT m.menu_id, m.name, m.price,"
                + " (SELECT COUNT(*) FROM " + TenantContext.table("recipe_item") + " r WHERE r.menu_id = m.menu_id) AS recipe_count"
                + " FROM " + TenantContext.table("menu") + " m"
                + " WHERE m.deleted_at IS NULL ORDER BY m.menu_id";
        return jdbcClient.sql(sql).query(ROW_MAPPER).list();
    }

    // [목적] 복사가 한 번이라도 됐는지 (삭제된 줄 포함). 0 이면 가입 때 복사가 실패한 것
    public boolean isEmpty(){
        String sql = "SELECT COUNT(*) FROM " + TenantContext.table("menu");
        return jdbcClient.sql(sql).query(Long.class).single() == 0;
    }

    // [목적] 삭제 안 된 메뉴의 이름 (레시피 조회·저장 때 "있는 메뉴인가" 확인 겸)
    public Optional<String> findActiveName(Long menuId){
        String sql = "SELECT name FROM " + TenantContext.table("menu")
                + " WHERE menu_id = ? AND deleted_at IS NULL";
        return jdbcClient.sql(sql).param(menuId).query(String.class).optional();
    }

    // Instant(시간대 없음) → DB 에는 UTC 기준 날짜·시각으로
    private static LocalDateTime toUtc(Instant instant){
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}