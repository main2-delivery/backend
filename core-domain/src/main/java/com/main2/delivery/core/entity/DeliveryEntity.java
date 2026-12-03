package com.main2.delivery.core.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Sort.Order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배달 (주문 1건 = 배달 1건, DUDU-101). 조리 완료 이벤트를 받으면 WAITING 으로 생김
// 상태 전환은 이 클래스의 메서드로만: WAITING → ASSIGNED → DELIVERING → DELIVERED
@Entity
@Table(name = "delivery")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "delivery_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private OrderEntity order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "robot_id")
    private RobotEntity robot;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DeliveryStatus status = DeliveryStatus.WAITING;

    @Column(name = "pickup_lat", nullable = false, precision = 10, scale = 7)
    private BigDecimal pickupLat;

    @Column(name = "pickup_lng", nullable = false, precision = 10, scale = 7)
    private BigDecimal pickupLng;

    @Column(name = "dropoff_lat", nullable = false, precision = 10, scale = 7)
    private BigDecimal dropoffLat;

    @Column(name = "dropoff_lng", nullable = false, precision = 10, scale = 7)
    private BigDecimal dropoffLng;

    @Column(name = "assigned_at")
    private LocalDateTime assigendAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Builder
    private DeliveryEntity(OrderEntity order, BigDecimal pickupLat, BigDecimal pickupLng,
            BigDecimal dropoffLat, BigDecimal dropoffLng) {
        this.order = order;
        this.pickupLat = pickupLat;
        this.pickupLng = pickupLng;
        this.dropoffLat = dropoffLat;
        this.dropoffLng = dropoffLng;
    }

    // 조리 완료된 주문으로 배달 만들기: 출발지 = 가게, 도착지 = 주문 배달지
    public static DeliveryEntity waitingFor(OrderEntity order) {
        return DeliveryEntity.builder()
                .order(order)
                .pickupLat(order.getStore().getLat())
                .pickupLng(order.getStore().getLng())
                .dropoffLat(order.getDeliveryLat())
                .dropoffLng(order.getDeliveryLng())
                .build();
    }

    // 로봇 배정: WAITING -> ASSIGNED
    public void assign(RobotEntity robot, LocalDateTime now){
        this.robot = robot;
        this.status = DeliveryStatus.ASSIGNED;
        this.assigendAt = now;
    }

    // 가게에서 출발: ASSIGNED -> DELIVERING
    public void start(LocalDateTime now){
        this.status = DeliveryStatus.DELIVERING;
        this.startedAt = now;
    }

    // 배달 완료: DELIVERING -> DELIVERED
    public void complete(LocalDateTime now){
        this.status = DeliveryStatus.DELIVERED;
        this.completedAt = now;
    }
}