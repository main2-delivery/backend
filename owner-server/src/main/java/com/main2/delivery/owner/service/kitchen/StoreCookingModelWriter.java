package com.main2.delivery.owner.service.kitchen;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.CookingModelStatus;
import com.main2.delivery.core.entity.CookingStoreModelEntity;
import com.main2.delivery.owner.repository.kitchen.CookingStoreModelRepository;

import lombok.RequiredArgsConstructor;

// 매장 학습 결과 저장 (DUDU-116 매장별 학습, V34). ml-python 호출은 트랜잭션 밖, 저장만 짧은 트랜잭션
@Component
@RequiredArgsConstructor
public class StoreCookingModelWriter {

    private final CookingStoreModelRepository repository;

    // 새 모델이 ACTIVE 면 같은 매장·source 의 이전 ACTIVE 를 RETIRED 로 내리고 저장
    @Transactional
    public CookingStoreModelEntity record(CookingStoreModelEntity model) {
        if (model.getStatus() == CookingModelStatus.ACTIVE) {
            repository.active(model.getStoreId(), model.getSource()).ifPresent(old -> old.retire(model.getCreatedAt()));
            repository.flush();
        }
        return repository.save(model);
    }
}
