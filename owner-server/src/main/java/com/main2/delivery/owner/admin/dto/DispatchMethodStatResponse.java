package com.main2.delivery.owner.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배차 방식별 비교 (#53, #39). 같은 기간의 NEAREST vs HUNGARIAN 을 나란히 보여줌
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DispatchMethodStatResponse {
    private String method;            // NEAREST / HUNGARIAN
    private long orders;              // 배차한 주문 수
    private long attempts;            // 배차 명령 수 (거절 포함)
    private double avgAttempts;       // 주문당 평균 시도 횟수 (1에 가까울수록 한 번에 성공)
    private double rejectRate;        // 거절 비율 0~1
    private Double avgDistanceM;      // 수락된 배차의 로봇 → 가게 평균 거리(m)
    private Double avgWaitSeconds;    // 조리 완료(배달 생성) → 로봇 배정까지 평균 대기(초)
}
