package com.main2.delivery.owner.admin.dto;

import java.math.BigDecimal;
import java.util.List;

import com.main2.delivery.core.event.DeliveryRoute;
import com.main2.delivery.owner.admin.AdminStatsRepository.ActiveDeliveryRow;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 진행 중 배달 하나 (#53 관제 경로 표시): 어느 로봇이 어느 가게에서 어느 집으로 가는지 + 지금 단계의 길
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActiveDeliveryResponse {
    private Long deliveryId;
    private Long orderId;
    private String status;          // WAITING(배차 대기) / ASSIGNED(가게로) / DELIVERING(고객에게)
    private Long robotId;           // 배차 전이면 null
    private String robotName;
    private String storeName;
    private BigDecimal pickupLat;
    private BigDecimal pickupLng;
    private BigDecimal dropoffLat;
    private BigDecimal dropoffLng;
    private String routePhase;      // 저장된 경로의 단계 (TO_STORE / TO_CUSTOMER), 경로 없으면 null
    private List<double[]> route;   // 지금 단계의 길 [위도, 경도]. 경로 없으면 null (배차 대기·저장 실패)

    public static ActiveDeliveryResponse from(ActiveDeliveryRow row, DeliveryRoute route) {
        return ActiveDeliveryResponse.builder()
                .deliveryId(row.deliveryId())
                .orderId(row.orderId())
                .status(row.status())
                .robotId(row.robotId())
                .robotName(row.robotName())
                .storeName(row.storeName())
                .pickupLat(row.pickupLat())
                .pickupLng(row.pickupLng())
                .dropoffLat(row.dropoffLat())
                .dropoffLng(row.dropoffLng())
                .routePhase(route == null ? null : route.phase())
                .route(route == null ? null : route.points())
                .build();
    }
}
