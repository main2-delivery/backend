package com.main2.delivery.delivery.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배달 상태 (관제·디버그용, GET /api/delivery/deliveries/{orderId})
@Getter 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
public class DeliveryResponse {
    private Long deliveryId;
    private Long orderId;
    private String status;
    private Long robotId;
    private String robotName;
    private BigDecimal robotLat;
    private BigDecimal robotLng;
    private BigDecimal pickupLat;
    private BigDecimal pickupLng;
    private BigDecimal dropoffLat;
    private BigDecimal dropoffLng;
    private LocalDateTime waitingSince;
    private LocalDateTime assignedAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private Integer dispatchDistanceM;

    public static DeliveryResponse from(DeliveryEntity delivery) {
        RobotEntity robot = delivery.getRobot(); // 배차 전에는 null
        return DeliveryResponse.builder()
                .deliveryId(delivery.getId())
                .orderId(delivery.getOrder().getId())
                .status(delivery.getStatus().name())
                .robotId(robot == null ? null : robot.getId())
                .robotName(robot == null ? null : robot.getName())
                .robotLat(robot == null ? null : robot.getLat())
                .robotLng(robot == null ? null : robot.getLng())
                .pickupLat(delivery.getPickupLat())
                .pickupLng(delivery.getPickupLng())
                .dropoffLat(delivery.getDropoffLat())
                .dropoffLng(delivery.getDropoffLng())
                .waitingSince(delivery.getCreatedAt())
                .assignedAt(delivery.getAssignedAt())
                .startedAt(delivery.getStartedAt())
                .completedAt(delivery.getCompletedAt())
                .dispatchDistanceM(delivery.getDispatchDistanceM())
                .build();
    }
}
