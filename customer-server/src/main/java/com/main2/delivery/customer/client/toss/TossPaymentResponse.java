package com.main2.delivery.customer.client.toss;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 토스 Paymment 객체 중 우리가 검증-저장에 쓰는 필드만 (나머지는 원문 pg_response로 보관)
@JsonIgnoreProperties (ignoreUnknown = true)
public record TossPaymentResponse (
    String paymentKey,
    String orderId,             // 우리가 보낸 pg_order_id
    String status,              // 승인 성공이면 DONE
    Integer totalAmount,        // 최초 결제 금약 (취소되어도 안 바뀜)
    Integer balanceAmount,      // 취소할 수 있는 남은 금액
    String method,              // 카드, 간편결제
    String currency,            // KRW
    String approvedAt,          // 2026-12-01T17:30:00+09:00
    List<TossCancel> cancels    // 취소 내역 (환불할 때마다 하나씩 쌓임)
){
    // 승인 시각을 한국 시간 LocalDateTime으로 (DB DATETIME 저장용)
    public LocalDateTime approvedAtKst(){
        if(approvedAt==null){
            return null;
        }
        return OffsetDateTime.parse(approvedAt).atZoneSameInstant(ZoneId.of("Asia/Seoul")).toLocalDateTime();
    }

    // 마지막 취소 건 (방금 한 환불)
    public TossCancel lastCancel() {
        return (cancels == null || cancels.isEmpty()) ? null : cancels.get(cancels.size() - 1);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TossCancel(String transactionKey, Integer cancelAmount, String canceledAt) {
        public LocalDateTime canceledAtKst() {
            if (canceledAt == null) {
                return null;
            }
            return OffsetDateTime.parse(canceledAt).atZoneSameInstant(ZoneId.of("Asia/Seoul")).toLocalDateTime();
        }
    }
}
