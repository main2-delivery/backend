package com.main2.delivery.core.entity;

import java.math.BigDecimal;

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
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배달 로봇 (#101). 시연용 5대는 V8 마이그레이션에 넣음
@Entity
@Table(name="robot")
@Getter 
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RobotEntity extends BaseTimeEntity{

    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name= "robot_id")
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String name;

    // 보도 / 차도 (#109)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private RobotType type = RobotType.SIDEWALK;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private RobotStatus status = RobotStatus.IDLE;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal lat;

    @Column (nullable = false, precision = 10, scale = 7)
    private BigDecimal lng;

    @Column (nullable = false)
    private int battery = 100;

    // 소속 거점 (#128). 배터리가 기준 밑이면 여기로 돌아가 충전. null이면 제자리 충전
    // 연관관계 대신 번호만: 이동 시뮬레이터가 트랜잭션 밖에서 로봇을 읽어서 지연 로딩을 피하려고
    @Column(name = "home_hub_id")
    private Long homeHubId;

    // 배차 동시성: 두 주문이 같은 대기 로봇을 동시에 잡으면 늦게 커밋한 쪽이 실패 (# 37)
    @Version 
    private Long version;

    public boolean isIdle() {
        return status == RobotStatus.IDLE;
    }

    // 배정: 대기 -> 배달 중 (대기 상태 확인은 부르는쪽 책임)
    public void startDelivery(){
       this.status = RobotStatus.DELIVERING;
    }

    // 배달 끝: 배달지에 선 채로 대기 (다음 배치는 이 위치에서 출발)
    public void finishDelivery(BigDecimal lat, BigDecimal lng){
        this.status = RobotStatus.IDLE;
        moveTo(lat, lng);
    }

    // 위치 갱신 (이동 시뮬레이션, # 37)
    public void moveTo(BigDecimal lat, BigDecimal lng){
        this.lat = lat;
        this.lng = lng;
    }

    // 배터리 사용: 배달 완료 때 움직인 거리만큼 한 번에 차감 (0 밑으로는 안 내려감)
    public void useBattery(int percent){
        this.battery = Math.max(0, this.battery - percent);
    }

    // 거점 복귀 시작: 대기(또는 방금 배달 끝) → 복귀 중 (#128). 배차 후보에서 빠짐
    public void startReturn(){
        this.status = RobotStatus.RETURNING;
    }

    // 거점 도착: 복귀 중 → 충전 중, 위치는 거점 좌표로 (#128)
    public void arriveHub(BigDecimal lat, BigDecimal lng){
        this.status = RobotStatus.CHARGING;
        moveTo(lat, lng);
    }

    public boolean hasHomeHub(){
        return homeHubId != null;
    }

    // 고장: 배차 명령을 고장으로 거절한 로봇은 정비 상태로 (#111)
    public void breakDown(){
        this.status = RobotStatus.MAINTENANCE;
    }

    // 수리 완료: 정비 → 대기 (#111)
    public void repair(){
        this.status = RobotStatus.IDLE;
    }
}
