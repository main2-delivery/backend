package com.main2.delivery.customer.dto.tracking;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.event.DeliveryRoute;
import com.main2.delivery.core.event.RobotLocation;

import lombok.Getter;

// 추적 화면 진입 시 한 번 받는 정보. 이후 변화는 SSE로
// remainingMinutes·pin은 로봇 이동(#37)·PIN 인증(#104) 후에 채움
@Getter
public class TrackingResponse {
    private final Long orderId;
    private final String status;
    private final TrackingPoint store;              // 가게 좌표
    private final TrackingPoint destination;        // 배달지 좌표 (주문 시점)
    private final String deliveryStatus;            // WAITING / ASSIGNED / DELIVERING / DELIVERED (배달 전이면 null)
    private final TrackingRobot robot;              // 배정 전이면 null
    private final LocalDateTime estimatedReadyAt;
    private final Integer remainingMinutes;         // #37
    private final String pin;                       // #104
    private final DeliveryRoute route;               // 로봇이 가는 길 (단계별 티맵 경로, 없으면 null)

    // delivery는 조리 완료 전이면 null, liveRobot은 로봇이 아직 안 움직였으면 null
    public TrackingResponse(OrderEntity order, LocalDateTime estimatedReadyAt, DeliveryEntity delivery, RobotLocation liveRobot, DeliveryRoute route) {
        this.orderId = order.getId();
        this.status = order.getStatus().name();
        this.store = new TrackingPoint(order.getStore().getLat(), order.getStore().getLng());
        this.destination = new TrackingPoint(order.getDeliveryLat(), order.getDeliveryLng());
        this.deliveryStatus = delivery == null ? null : delivery.getStatus().name();
        this.robot = delivery == null ? null : TrackingRobot.from(delivery, liveRobot);
        this.estimatedReadyAt = estimatedReadyAt;
        this.remainingMinutes = null;
        this.pin = null;
        this.route = route;
    }
}