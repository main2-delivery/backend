package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배차 시도 이력 (#111). 배차 명령 1번 = 1줄
// 기록용이라 연관관계(@ManyToOne) 없이 번호·이름만 복사해 둠
//  → 조회하거나 SSE로 보낼 때 지연 로딩 걱정이 없고, 당시 값이 그대로 남음
@Entity
@Table(name = "dispatch_attempt")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DispatchAttemptEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attempt_id")
    private Long id;

    @Column(name = "delivery_id", nullable = false)
    private Long deliveryId;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "robot_id", nullable = false)
    private Long robotId;

    @Column(name = "robot_name", nullable = false, length = 30)
    private String robotName;

    @Column(name = "round_no", nullable = false)
    private int roundNo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DispatchResult result;

    // 수락이면 null
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private RejectReason reason;

    @Column(name = "distance_m", nullable = false)
    private int distanceM;

    // 이 시도를 만든 배차 방식 (#39). NEAREST / HUNGARIAN. 방식별 Before/After 비교용
    // 방식 enum은 배달 서버에 있어서 문자열로 저장
    @Column(name = "dispatch_method", nullable = false, length = 20)
    private String dispatchMethod;

    // 배차 명령 당시 배터리·날씨 (#128). 학습 배차의 입력. V31 이전 행은 null
    @Column(name = "robot_battery")
    private Integer robotBattery;

    @Column(length = 20)
    private String weather;

    @Column(name = "attempted_at", nullable = false)
    private LocalDateTime attemptedAt;

    // 시도 한 번 기록 (정적 팩토리)
    public static DispatchAttemptEntity of(DeliveryEntity delivery, RobotEntity robot, int roundNo,
            DispatchResult result, RejectReason reason, int distanceM, String dispatchMethod, String weather,
            LocalDateTime attemptedAt) {
        DispatchAttemptEntity attempt = new DispatchAttemptEntity();
        attempt.deliveryId = delivery.getId();
        attempt.orderId = delivery.getOrder().getId();
        attempt.robotId = robot.getId();
        attempt.robotName = robot.getName();
        attempt.roundNo = roundNo;
        attempt.result = result;
        attempt.reason = reason;
        attempt.distanceM = distanceM;
        attempt.dispatchMethod = dispatchMethod;
        attempt.robotBattery = robot.getBattery();
        attempt.weather = weather;
        attempt.attemptedAt = attemptedAt;
        return attempt;
    }
}