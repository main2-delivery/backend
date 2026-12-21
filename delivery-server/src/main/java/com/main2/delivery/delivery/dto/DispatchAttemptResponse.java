package com.main2.delivery.delivery.dto;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.DispatchAttemptEntity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배차 시도 한 줄 (#111). 조회 API와 관제 SSE가 같이 씀
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DispatchAttemptResponse {
    private Long attemptId;
    private Long orderId;
    private Long deliveryId;
    private Long robotId;
    private String robotName;
    private int roundNo; // 몇 번째 회차
    private String result; // ACCEPTED / REJECTED
    private String reason; // FAULT / LOW_BATTERY / NO_RESPONSE (수락이면 null)
    private int distanceM; // 로봇 → 가게 직선거리
    private String dispatchMethod; // 배차 방식 NEAREST / HUNGARIAN (#39)
    private LocalDateTime attemptedAt;

    public static DispatchAttemptResponse from(DispatchAttemptEntity attempt) {
        return DispatchAttemptResponse.builder()
                .attemptId(attempt.getId())
                .orderId(attempt.getOrderId())
                .deliveryId(attempt.getDeliveryId())
                .robotId(attempt.getRobotId())
                .robotName(attempt.getRobotName())
                .roundNo(attempt.getRoundNo())
                .result(attempt.getResult().name())
                .reason(attempt.getReason() == null ? null : attempt.getReason().name())
                .distanceM(attempt.getDistanceM())
                .dispatchMethod(attempt.getDispatchMethod())
                .attemptedAt(attempt.getAttemptedAt())
                .build();
    }
}