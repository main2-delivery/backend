package com.main2.delivery.customer.repository.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.PaymentCancelEntity;
import com.main2.delivery.core.entity.PaymentCancelStatus;

public interface PaymentCancelRepository extends JpaRepository<PaymentCancelEntity, Long>{

    // [1] 응답 없이 멈춘 환불: REQUESTED인 채로 기준 시각보다 오래된 것
    @Query("SELECT c FROM PaymentCancelEntity c WHERE c.status = :status AND c.updatedAt < :cutoff ORDER BY c.id")
    List<PaymentCancelEntity> findStuck(@Param("status") PaymentCancelStatus status,
                                        @Param("cutoff") LocalDateTime cutoff, Pageable pageable);

    // [2] 환불 성공 기록: REQUESTED일 때만 (이미 처리된 환불을 두 번 기록하지 않게)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentCancelEntity c SET c.status = :done, c.transactionKey = :transactionKey, " +
           "c.canceledAt = :canceledAt, c.pgResponse = :raw WHERE c.id = :id AND c.status = :requested")
    int markDoneIfRequested(@Param("id") Long id,
                            @Param("requested") PaymentCancelStatus requested,
                            @Param("done") PaymentCancelStatus done,
                            @Param("transactionKey") String transactionKey,
                            @Param("canceledAt") LocalDateTime canceledAt,
                            @Param("raw") String raw);

    // [3] 환불 실패 기록: REQUESTED일 때만. 0이면 잔액도 되돌리지 않음 (잔액 두 번 복구 방지)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PaymentCancelEntity c SET c.status = :failed, c.pgResponse = :raw " +
           "WHERE c.id = :id AND c.status = :requested")
    int markFailedIfRequested(@Param("id") Long id,
                              @Param("requested") PaymentCancelStatus requested,
                              @Param("failed") PaymentCancelStatus failed,
                              @Param("raw") String raw);

    // [4] 결제의 환불 내역 (오래된 순)
    List<PaymentCancelEntity> findByPaymentIdOrderByIdAsc(Long paymentId);

    // [5] 이 토스 취소 거래가 이미 기록돼 있는지 (웹훅 재전송·우리 환불과 중복 방지)
    boolean existsByTransactionKey(String transactionKey);

    // [6] 진행 중인 환불(REQUESTED)이 있는지
    boolean existsByPaymentIdAndStatus(Long paymentId, PaymentCancelStatus status);
}