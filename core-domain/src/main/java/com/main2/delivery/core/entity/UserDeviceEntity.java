package com.main2.delivery.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 푸시를 받을 기기 (고객 1명이 기기 여러 대 가능, 토큰 하나는 한 사람에게만)
@Entity
@Table(name = "user_device")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserDeviceEntity extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "device_id")
    private Long id;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;           // 같은 폰에서 다른 계정으로 로그인하면 바뀜

    @Column(name = "fcm_token", nullable = false, length = 255)
    private String fcmToken;

    @Builder
    private UserDeviceEntity(UserEntity user, String fcmToken) {
        this.user = user;
        this.fcmToken = fcmToken;
    }
}