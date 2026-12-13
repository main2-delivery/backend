package com.main2.delivery.customer.repository.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.main2.delivery.core.entity.ReconciliationType;
import com.main2.delivery.customer.dto.payment.TossCheckTarget;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;

import lombok.RequiredArgsConstructor;

// 결제 대사 검사용 조회 (읽기 전용 리포트라 엔티티 대신 SQL로)
// 결제 기능 전에 만든 옛날 주문(payment 행 없음)은 JOIN에서 빠짐
@Repository 
@RequiredArgsConstructor 
public class ReconciliationQueryRepository {
    private static final String ACTIVE_ORDER = "('PENDING','ACCEPTED','COOKING','COOKED','DELIVERING','DELIVERED')";
    private static final String ENDED_ORDER = "('CANCELED','REJECTED','PAYMENT_EXPIRED')";

    private final JdbcTemplate jdbcTemplate;

    // [1] 환불 안 된 결제: 승인됐고 잔액이 남았는데 주문은 끝남 (진행 중인 환불 없음)
    //     실패 횟수가 maxAttempts 이상이면 자동 재시도 중단(REFUND_GAVE_UP), 아니면 REFUND_MISSING
    public List<ReconciliationItem> findRefundMissing(LocalDateTime cutoff, long maxAttempts){
        String sql = "SELECT p.payment_id, p.order_id, o.status AS order_status, p.balance_amount, "
                + "(SELECT COUNT(*) FROM payment_cancel f WHERE f.payment_id = p.payment_id AND f.status = 'FAILED') AS failed_count "
                + "FROM payment p JOIN orders o ON o.order_id = p.order_id "
                + "WHERE p.status IN ('DONE','PARTIAL_CANCELED') AND p.balance_amount > 0 "
                + "AND o.status IN " + ENDED_ORDER + " AND o.updated_at < ? "
                + "AND NOT EXISTS (SELECT 1 FROM payment_cancel r WHERE r.payment_id = p.payment_id AND r.status = 'REQUESTED') "
                + "ORDER BY p.payment_id";
        return jdbcTemplate.query(sql, (rs, i) -> {
            long failed = rs.getLong("failed_count");
            ReconciliationType type = failed >= maxAttempts ? ReconciliationType.REFUND_GAVE_UP : ReconciliationType.REFUND_MISSING;
            return new ReconciliationItem(type, rs.getLong("order_id"), rs.getLong("payment_id"),
                    "주문=" + rs.getString("order_status") + ", 잔액=" + rs.getInt("balance_amount") + ", 환불 실패=" + failed + "회");
        }, cutoff);
    }

    // [2] 승인 중으로 멈춘 결제
    public List<ReconciliationItem> findConfirmStuck(LocalDateTime cutoff){
        String sql = "SELECT payment_id, order_id, updated_at FROM payment "
                + "WHERE status = 'CONFIRMING' AND updated_at < ? ORDER BY payment_id";
        return jdbcTemplate.query(sql, (rs, i) -> new ReconciliationItem(ReconciliationType.CONFIRM_STUCK,
                rs.getLong("order_id"), rs.getLong("payment_id"),
                "CONFIRMING since " + rs.getTimestamp("updated_at").toLocalDateTime()), cutoff);
    }

    // [3] 환불 요청으로 멈춘 환불
    public List<ReconciliationItem> findRefundStuck(LocalDateTime cutoff){
        String sql = "SELECT c.cancel_id, c.payment_id, p.order_id, c.updated_at FROM payment_cancel c "
                + "JOIN payment p ON p.payment_id = c.payment_id "
                + "WHERE c.status = 'REQUESTED' AND c.updated_at < ? ORDER BY c.cancel_id";
        return jdbcTemplate.query(sql, (rs, i) -> new ReconciliationItem(ReconciliationType.REFUND_STUCK,
                rs.getLong("order_id"), rs.getLong("payment_id"),
                "cancelId=" + rs.getLong("cancel_id") + ", REQUESTED since " + rs.getTimestamp("updated_at").toLocalDateTime()), cutoff);
    }

    // [4] 결제 안 된 주문이 진행 중 (승인 전·실패·만료 결제인데 주문은 접수 이후)
    public List<ReconciliationItem> findUnpaidOrderActive(){
        String sql = "SELECT p.payment_id, p.order_id, o.status AS order_status, p.status AS payment_status "
                + "FROM payment p JOIN orders o ON o.order_id = p.order_id "
                + "WHERE o.status IN " + ACTIVE_ORDER + " AND p.status NOT IN ('DONE','PARTIAL_CANCELED','CANCELED') "
                + "ORDER BY p.payment_id";
        return jdbcTemplate.query(sql, (rs, i) -> new ReconciliationItem(ReconciliationType.UNPAID_ORDER_ACTIVE,
                rs.getLong("order_id"), rs.getLong("payment_id"),
                "주문=" + rs.getString("order_status") + ", 결제=" + rs.getString("payment_status")));
    }

    // [5] 전액 환불된 결제의 주문이 진행 중
    public List<ReconciliationItem> findRefundedOrderActive(){
        String sql = "SELECT p.payment_id, p.order_id, o.status AS order_status "
                + "FROM payment p JOIN orders o ON o.order_id = p.order_id "
                + "WHERE o.status IN " + ACTIVE_ORDER + " AND p.status = 'CANCELED' "
                + "ORDER BY p.payment_id";
        return jdbcTemplate.query(sql, (rs, i) -> new ReconciliationItem(ReconciliationType.REFUNDED_ORDER_ACTIVE,
                rs.getLong("order_id"), rs.getLong("payment_id"),
                "주문=" + rs.getString("order_status") + ", 결제=CANCELED"));
    }

    // [6] 잔액 장부 불일치: 잔액 = 결제 금액 - (환불 완료 + 환불 진행 중)이어야 함
    //     (REQUESTED도 빼는 이유: 환불 요청 때 잔액을 먼저 차감하기 때문)
    public List<ReconciliationItem> findBalanceMismatch(){
        String sql = "SELECT p.payment_id, p.order_id, p.amount, p.balance_amount, "
                + "COALESCE(SUM(CASE WHEN c.status IN ('DONE','REQUESTED') THEN c.cancel_amount ELSE 0 END), 0) AS deducted "
                + "FROM payment p LEFT JOIN payment_cancel c ON c.payment_id = p.payment_id "
                + "WHERE p.status IN ('DONE','PARTIAL_CANCELED','CANCELED') "
                + "GROUP BY p.payment_id, p.order_id, p.amount, p.balance_amount "
                + "HAVING p.balance_amount <> p.amount - deducted "
                + "ORDER BY p.payment_id";
        return jdbcTemplate.query(sql, (rs, i) -> new ReconciliationItem(ReconciliationType.BALANCE_MISMATCH,
                rs.getLong("order_id"), rs.getLong("payment_id"),
                "금액=" + rs.getInt("amount") + ", 잔액=" + rs.getInt("balance_amount") + ", 환불(완료+진행)=" + rs.getInt("deducted")));
    }

    // [7] 토스와 비교할 결제: 최근 생성된 결제 + 이미 토스 불일치로 미해결인 결제
    //     승인 중(CONFIRMING)·환불 요청 중(REQUESTED)은 진행 중이라 제외 (복구·재시도 스케줄러 담당)
    public List<TossCheckTarget> findTossTargets(LocalDateTime since){
        String sql = "SELECT p.payment_id, p.order_id, p.pg_order_id, p.status, p.balance_amount FROM payment p "
                + "WHERE (p.created_at >= ? OR p.payment_id IN ("
                + "    SELECT r.payment_id FROM payment_reconciliation r "
                + "    WHERE r.type = 'TOSS_MISMATCH' AND r.status IN ('OPEN','ACKNOWLEDGED'))) "
                + "AND p.status <> 'CONFIRMING' "
                + "AND NOT EXISTS (SELECT 1 FROM payment_cancel c WHERE c.payment_id = p.payment_id AND c.status = 'REQUESTED') "
                + "ORDER BY p.payment_id";
        return jdbcTemplate.query(sql, (rs, i) -> new TossCheckTarget(rs.getLong("payment_id"), rs.getLong("order_id"),
                rs.getString("pg_order_id"), rs.getString("status"), rs.getInt("balance_amount")), since);
    }
}