package com.main2.delivery.owner.service.kitchen;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.core.entity.CookingModelStatus;
import com.main2.delivery.owner.repository.kitchen.CookingModelRepository;

import lombok.RequiredArgsConstructor;

// 재학습 결과 저장 (DUDU-116, V30). ml-python 호출은 트랜잭션 밖, 저장만 짧은 트랜잭션
@Component
@RequiredArgsConstructor
public class CookingModelWriter {

    private final CookingModelRepository cookingModelRepository;

    // 새 모델이 ACTIVE 면 이전 ACTIVE 를 RETIRED 로 내리고 저장
    @Transactional
    public CookingModelEntity record(CookingModelEntity model) {
        if (model.getStatus() == CookingModelStatus.ACTIVE) {
            cookingModelRepository.active(model.getSource()).ifPresent(old -> old.retire(model.getCreatedAt()));
            cookingModelRepository.flush();   // 이전 ACTIVE 를 먼저 내림 (source 별 ACTIVE 1개)
        }
        return cookingModelRepository.save(model);
    }
}
