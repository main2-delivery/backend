package com.main2.delivery.customer.repository.payment;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    // 승인 시작: READY → CONFIRMING (동시에 온 두 번째 요청은 0건 → 409)
    default int markConfirming(Long id) {
        return changeStatus(id, PaymentStatus.READY, PaymentStatus.CONFIRMING);
    }

    // 결과를 모를 때·우리 설정 오류일 때: CONFIRMING → READY (같은 멱등키로 다시 시도 가능)
    default int releaseConfirming(Long id) {
        return changeStatus(id, PaymentStatus.CONFIRMING, PaymentStatus.READY);
    }
}