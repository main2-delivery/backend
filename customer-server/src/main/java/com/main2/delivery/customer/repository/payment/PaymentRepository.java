package com.main2.delivery.customer.repository.payment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentCancelStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    // 주문의 결제 (주문 1건 = 결제 1건)
    Optional<PaymentEntity> findByOrderId(Long orderId);

    // 토스 orderId로 결제 찾기 (승인 요청)
    Optional<PaymentEntity> findByPgOrderId(String pgOrderId);

    // [1] 조건부 상태 변경: 지금 from일 때만 to로. 바뀐 행 수 반환 (0이면 다른 요청이 먼저 바꿈)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.status = :to WHERE p.id = :id AND p.status = :from")
    int changeStatus(@Param("id") Long id, @Param("from") PaymentStatus from, @Param("to") PaymentStatus to);

    // [2] 실패한 결제 다시 시도: FAILED → READY + 새 멱등키 (다른 결제 키로 같은 멱등키를 쓰면 토스가 거절)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.status = :ready, p.idempotencyKey = :key, p.failCode = null, p.failMessage = null "
            + "WHERE p.id = :id AND p.status = :failed")
    int resetForRetry(@Param("id") Long id, @Param("key") String key,
                      @Param("failed") PaymentStatus failed, @Param("ready") PaymentStatus ready);

    // [3] 환불할 금액만큼 잔액 차감. 잔액이 모자라면 0건 → 이중 환불 방지
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.balanceAmount = p.balanceAmount - :amount "
            + "WHERE p.id = :id AND :amount > 0 AND p.balanceAmount >= :amount")
    int deductBalance(@Param("id") Long id, @Param("amount") int amount);

    // [4] 토스 환불이 실패하면 차감했던 잔액을 되돌림 (돈이 안 돌아갔으니 잔액도 그대로여야 함)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.balanceAmount = p.balanceAmount + :amount WHERE p.id = :id")
    int restoreBalance(@Param("id") Long id, @Param("amount") int amount);

    // [5] 만료 대상: 승인 전(READY·FAILED)인 채로 기준 시각보다 오래된 결제 (idx_payment_status 사용)
    @Query("SELECT p FROM PaymentEntity p WHERE p.status IN :statuses AND p.createdAt < :cutoff ORDER BY p.createdAt")
    List<PaymentEntity> findExpirable(@Param("statuses") List<PaymentStatus> statuses,
                                      @Param("cutoff") LocalDateTime cutoff, Pageable pageable);

    // [6] 조건부 만료: 아직 승인 전일 때만 EXPIRED (그사이 승인이 시작됐으면 0건 → 건너뜀)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.status = :expired WHERE p.id = :id AND p.status IN :waiting")
    int expireIfWaiting(@Param("id") Long id, @Param("waiting") List<PaymentStatus> waiting,
                        @Param("expired") PaymentStatus expired);

    // [7] 오래 멈춘 결제: 이 상태로 바뀐 지(updated_at) 기준 시각이 지난 것
    //     (created_at이 아니라 updated_at: 결제 페이지에 오래 있다가 방금 승인 시작한 건 건드리지 않게)
    @Query("SELECT p FROM PaymentEntity p WHERE p.status = :status AND p.updatedAt < :cutoff ORDER BY p.updatedAt")
    List<PaymentEntity> findStuck(@Param("status") PaymentStatus status,
                                  @Param("cutoff") LocalDateTime cutoff, Pageable pageable);

    // [8] 복구: 승인 중(CONFIRMING)일 때만 토스 승인 기록을 남기고 DONE (즉시 보상·스케줄러가 겹쳐도 1번)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.status = :done, p.paymentKey = :paymentKey, p.method = :method, "
            + "p.approvedAt = :approvedAt, p.pgResponse = :raw WHERE p.id = :id AND p.status = :confirming")
    int markApprovedIfConfirming(@Param("id") Long id, @Param("paymentKey") String paymentKey,
                                 @Param("method") String method, @Param("approvedAt") LocalDateTime approvedAt,
                                 @Param("raw") String raw, @Param("confirming") PaymentStatus confirming,
                                 @Param("done") PaymentStatus done);

    // [9] 복구: 토스에 승인 기록이 없으면 CONFIRMING → FAILED (돈 안 나감)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.status = :failed, p.failCode = :code, p.failMessage = :message, "
            + "p.pgResponse = :raw WHERE p.id = :id AND p.status = :confirming")
    int markFailedIfConfirming(@Param("id") Long id, @Param("code") String code, @Param("message") String message,
                               @Param("raw") String raw, @Param("confirming") PaymentStatus confirming,
                               @Param("failed") PaymentStatus failed);

    // [10] 외부 취소 반영: 우리 잔액이 그대로일 때만 토스 잔액으로 맞춤 (동시에 온 웹훅·우리 환불과 겹치면 0건)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentEntity p SET p.balanceAmount = :tossBalance WHERE p.id = :id AND p.balanceAmount = :expected")
    int syncBalanceIfUnchanged(@Param("id") Long id, @Param("expected") int expected, @Param("tossBalance") int tossBalance);

    // 승인 시작: READY → CONFIRMING (동시에 온 두 번째 요청은 0건 → 409)
    default int markConfirming(Long id) {
        return changeStatus(id, PaymentStatus.READY, PaymentStatus.CONFIRMING);
    }

    // 결과를 모를 때·우리 설정 오류일 때: CONFIRMING → READY (같은 멱등키로 다시 시도 가능)
    default int releaseConfirming(Long id) {
        return changeStatus(id, PaymentStatus.CONFIRMING, PaymentStatus.READY);
    }

    // [N] 환불해야 하는데 안 된 결제: 승인(DONE)된 채 잔액이 남았는데 주문은 취소·거절·만료
    //     진행 중인 환불(REQUESTED)이 없고, 실패가 maxAttempts번 미만인 것만
    @Query("SELECT p FROM PaymentEntity p JOIN FETCH p.order o " +
           "WHERE p.status = :paid AND p.balanceAmount > 0 AND o.status IN :orderStatuses AND o.updatedAt < :cutoff " +
           "AND NOT EXISTS (SELECT c.id FROM PaymentCancelEntity c WHERE c.payment = p AND c.status = :requested) " +
           "AND (SELECT COUNT(f) FROM PaymentCancelEntity f WHERE f.payment = p AND f.status = :failed) < :maxAttempts " +
           "ORDER BY p.id")
    List<PaymentEntity> findRefundNeeded(@Param("paid") PaymentStatus paid,
                                         @Param("orderStatuses") List<OrderStatus> orderStatuses,
                                         @Param("requested") PaymentCancelStatus requested,
                                         @Param("failed") PaymentCancelStatus failed,
                                         @Param("maxAttempts") long maxAttempts,
                                         @Param("cutoff") LocalDateTime cutoff, Pageable pageable);
}