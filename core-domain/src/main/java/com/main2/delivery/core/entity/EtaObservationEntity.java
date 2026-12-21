package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 도착 예측 비교 기록 (DUDU-41 3차). 배달 1건 = 1줄
// 기록용이라 연관관계 없이 번호만 복사해 둠 (당시 값 그대로 남김)
@Entity
@Table(name = "eta_observation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EtaObservationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "observation_id")
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "actual_seconds", nullable = false)
    private int actualSeconds;

    @Column(nullable = false)
    private int crosswalks;

    @Column(name = "p1_base")
    private Double p1Base;

    @Column(name = "p2_base")
    private Double p2Base;

    @Column(name = "p3_base")
    private Double p3Base;

    @Column(name = "p1_factor", nullable = false)
    private double p1Factor;

    @Column(name = "p2_factor", nullable = false)
    private double p2Factor;

    @Column(name = "p3_factor", nullable = false)
    private double p3Factor;

    @Column(name = "time_scale", nullable = false)
    private int timeScale;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "actual_ms")
    private Long actualMs;

    // 배달 한 건 기록 (정적 팩토리)
    public static EtaObservationEntity of(Long orderId, Long storeId, long actualMs, int crosswalks,
            Double p1Base, Double p2Base, Double p3Base,
            double p1Factor, double p2Factor, double p3Factor, int timeScale) {
        EtaObservationEntity o = new EtaObservationEntity();
        o.orderId = orderId;
        o.storeId = storeId;
        o.crosswalks = crosswalks;
        o.p1Base = p1Base;
        o.p2Base = p2Base;
        o.p3Base = p3Base;
        o.p1Factor = p1Factor;
        o.p2Factor = p2Factor;
        o.p3Factor = p3Factor;
        o.timeScale = timeScale;
        o.createdAt = LocalDateTime.now();
        o.actualSeconds = (int) Math.round(actualMs / 1000.0);
        o.actualMs = actualMs;
        return o;
    }
}