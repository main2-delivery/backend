package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 조리 시간 모델 재학습 기록 (DUDU-116 노트북 07, V30). 재학습 1번 = 1줄
@Entity
@Table(name = "cooking_model")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CookingModelEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "cooking_model_id")
    private Long id;

    @Column(nullable = false, length = 64)
    private String version;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private CookingDataSource source;

    @Column(name = "base_version", nullable = false, length = 64)
    private String baseVersion;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private CookingModelStatus status;

    @Column(name = "train_count", nullable = false)
    private int trainCount;

    @Column(name = "gate_count", nullable = false)
    private int gateCount;

    @Column(name = "trained_until", nullable = false)
    private LocalDateTime trainedUntil;

    @Column(name = "old_mae", nullable = false)
    private double oldMae;

    @Column(name = "new_mae", nullable = false)
    private double newMae;

    @Column(name = "old_pinball", nullable = false)
    private double oldPinball;

    @Column(name = "new_pinball", nullable = false)
    private double newPinball;

    @Column(name = "old_coverage", nullable = false)
    private double oldCoverage;

    @Column(name = "new_coverage", nullable = false)
    private double newCoverage;

    @Column(name = "train_seconds", nullable = false)
    private double trainSeconds;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "activated_at")
    private LocalDateTime activatedAt;

    @Column(name = "retired_at")
    private LocalDateTime retiredAt;

    // ml-python 재학습 결과 1건. promoted 면 ACTIVE, 아니면 REJECTED
    public static CookingModelEntity of(String version, CookingDataSource source, String baseVersion, boolean promoted,
            int trainCount, int gateCount, LocalDateTime trainedUntil, Scores old, Scores now, double trainSeconds,
            LocalDateTime createdAt) {
        CookingModelEntity m = new CookingModelEntity();
        m.version = version;
        m.source = source;
        m.baseVersion = baseVersion;
        m.status = promoted ? CookingModelStatus.ACTIVE : CookingModelStatus.REJECTED;
        m.trainCount = trainCount;
        m.gateCount = gateCount;
        m.trainedUntil = trainedUntil;
        m.oldMae = old.mae();
        m.newMae = now.mae();
        m.oldPinball = old.pinball();
        m.newPinball = now.pinball();
        m.oldCoverage = old.coverage();
        m.newCoverage = now.coverage();
        m.trainSeconds = trainSeconds;
        m.createdAt = createdAt;
        m.activatedAt = promoted ? createdAt : null;
        return m;
    }

    // 다음 모델이 ACTIVE 가 되면 내려감
    public void retire(LocalDateTime at) {
        if (status != CookingModelStatus.ACTIVE) {
            throw new IllegalStateException("ACTIVE 모델만 내릴 수 있습니다.");
        }
        status = CookingModelStatus.RETIRED;
        retiredAt = at;
    }

    // 같은 검증 구간 성능: P50 MAE, P75 Pinball, P75 완료율
    public record Scores(double mae, double pinball, double coverage) {
    }
}
