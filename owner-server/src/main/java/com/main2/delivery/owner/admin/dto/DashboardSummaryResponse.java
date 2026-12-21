package com.main2.delivery.owner.admin.dto;

import java.time.LocalDate;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관리자 대시보드 숫자들 (#53). 기간 = from 0시 ~ to 다음날 0시 전 (한국 시간). 기본은 오늘 하루
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardSummaryResponse {
    private LocalDate from;
    private LocalDate to;
    private Map<String, Long> orderCounts;     // 기간 내 주문 상태별 건수 (PENDING: 3, DELIVERED: 10 ...)
    private long sales;                         // 거래액: 접수 이후 주문의 결제 금액 합 (고객이 낸 돈 전체. 결제 전·취소·거절 제외)
    private long commissionRevenue;             // 수수료 수익: 기간 내 배달 완료 주문의 중개 수수료 합 (플랫폼이 실제로 버는 돈)
    private long settledCount;                  // 수수료 수익에 들어간 배달 완료 건수
    private Map<String, Long> deliveryCounts;  // 기간 내 생긴 배달 상태별 건수
    private Double avgDeliveryMinutes;          // 기간 내 완료된 배달의 평균 시간 (로봇 배정 → 배달 완료). 없으면 null
    private Map<String, Long> robotCounts;     // 지금 로봇 상태별 대수 (기간과 무관, IDLE / DELIVERING / MAINTENANCE)
}
