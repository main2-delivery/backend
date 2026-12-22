package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 가게 주방 모드 — 기본·자동 접수·바쁨 (DUDU-68·119, V29)
// 줄이 없으면 MANUAL 로 봄 → 처음 바꿀 때 of(storeId)로 만들고 저장
@Entity
@Table(name = "store_kitchen")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreKitchenEntity {

    @Id
    @Column(name = "store_id")
    private Long storeId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "kitchen_mode", nullable = false, length = 10)
    private KitchenMode kitchenMode;

    @Column(name = "mode_changed_at")
    private LocalDateTime modeChangedAt;

    // 처음 만들 때는 기본 모드
    public static StoreKitchenEntity of(Long storeId) {
        StoreKitchenEntity kitchen = new StoreKitchenEntity();
        kitchen.storeId = storeId;
        kitchen.kitchenMode = KitchenMode.MANUAL;
        return kitchen;
    }

    // 모드 바꾸기. 같은 값이면 시각도 그대로 (괜히 바뀐 것처럼 보이지 않게)
    public void changeMode(KitchenMode mode, LocalDateTime now) {
        if (mode == null) {
            throw new IllegalArgumentException("주방 모드가 없습니다.");
        }
        if (kitchenMode == mode) {
            return;
        }
        kitchenMode = mode;
        modeChangedAt = now;
    }
}
