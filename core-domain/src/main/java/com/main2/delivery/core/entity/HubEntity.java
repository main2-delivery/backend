package com.main2.delivery.core.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 로봇 거점 (#128): 배터리가 모자란 로봇이 돌아가 충전하는 곳. 시연용 2곳은 V31 마이그레이션에 넣음
// 로봇은 연관관계 대신 home_hub_id 번호만 가짐 (이동 시뮬레이터가 트랜잭션 밖에서 로봇을 읽어서 지연 로딩을 피하려고)
@Entity
@Table(name = "hub")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HubEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "hub_id")
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String name;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal lat;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal lng;
}
