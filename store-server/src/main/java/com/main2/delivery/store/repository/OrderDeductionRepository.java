package com.main2.delivery.store.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class OrderDeductionRepository {
    private final JdbcClient jdbcClient;

    // [목적] "이 주문 차감 시작" 표시. 처음이면 true, 이미 처리한 주문이면 false
    //  INSERT IGNORE: PK 중복이면 예외 대신 0줄 → 트랜잭션을 망가뜨리지 않고 조용히 건너뜀
    //  같은 주문이 동시에 두 번 오면 두 번째는 첫 번째가 커밋될 때까지 기다렸다가 0줄 (첫 번째가 실패하면 두 번째가 처리)
    public boolean markIfFirst(Long orderId, Instant acceptedAt){
        String sql = "INSERT IGNORE INTO " + TenantContext.table("order_deduction")
                + " (order_id, accepted_at) VALUES (?, ?)";
        LocalDateTime at = acceptedAt == null ? null : LocalDateTime.ofInstant(acceptedAt, ZoneOffset.UTC);
        return jdbcClient.sql(sql).params(orderId, at).update() == 1;
    }

    // [목적] 주문의 메뉴별 수량 저장 (실사 보정 학습용). 메뉴별로 합친 값을 받음 → 메뉴 하나에 한 줄
    //  markIfFirst 가 true 일 때만 부르므로 같은 주문이 두 번 들어올 일은 없음
    public void insertItems(Long orderId, Map<Long, Long> menuCounts){
        String sql = "INSERT INTO " + TenantContext.table("order_deduction_item")
                + " (order_id, menu_id, quantity) VALUES (?, ?, ?)";
        for (Map.Entry<Long, Long> menu : menuCounts.entrySet()){
            jdbcClient.sql(sql).params(orderId, menu.getKey(), menu.getValue()).update();
        }
    }

    // [목적] 이 주문을 차감했는지 (취소 이벤트가 왔을 때 확인용)
    public boolean exists(Long orderId){
        String sql = "SELECT COUNT(*) FROM " + TenantContext.table("order_deduction") + " WHERE order_id = ?";
        return jdbcClient.sql(sql).param(orderId).query(Long.class).single() > 0;
    }
}
