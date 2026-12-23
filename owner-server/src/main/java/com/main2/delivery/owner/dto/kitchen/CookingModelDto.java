package com.main2.delivery.owner.dto.kitchen;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.CookingModelEntity;

// 재학습 1건 (DUDU-116, V30). status: ACTIVE(지금 모델) / REJECTED(검증 탈락, 기존 유지) / RETIRED(교체돼 내려감)
// old·new: 같은 검증 구간에서 기존·후보 모델 성능 (MAE·Pinball 가상 분, coverage = P75 안에 끝난 비율)
public record CookingModelDto(
        String version, String source, String baseVersion, String status,
        int trainCount, int gateCount, LocalDateTime trainedUntil,
        double oldMae, double newMae, double oldPinball, double newPinball, double oldCoverage, double newCoverage,
        double trainSeconds, LocalDateTime createdAt) {

    public static CookingModelDto from(CookingModelEntity m) {
        return new CookingModelDto(m.getVersion(), m.getSource().name(), m.getBaseVersion(), m.getStatus().name(),
                m.getTrainCount(), m.getGateCount(), m.getTrainedUntil(),
                m.getOldMae(), m.getNewMae(), m.getOldPinball(), m.getNewPinball(), m.getOldCoverage(), m.getNewCoverage(),
                m.getTrainSeconds(), m.getCreatedAt());
    }
}
