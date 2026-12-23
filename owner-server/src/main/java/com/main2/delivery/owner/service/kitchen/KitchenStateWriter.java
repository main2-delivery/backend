package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.StoreKitchenEntity;
import com.main2.delivery.owner.repository.kitchen.StoreKitchenRepository;

import lombok.RequiredArgsConstructor;

// store_kitchen 조회·변경 (DUDU-119). 주방 모드 서비스가 짧은 트랜잭션으로만 씀
@Component
@RequiredArgsConstructor
public class KitchenStateWriter {

    private final StoreKitchenRepository kitchens;

    // 가게 주방 상태 (행이 없으면 기본 모드로 만들어 돌려줌, 저장은 안 함)
    @Transactional(readOnly = true)
    public StoreKitchenEntity kitchen(Long storeId) {
        return kitchens.findById(storeId).orElseGet(() -> StoreKitchenEntity.of(storeId));
    }

    // 모드 바꾸기. 처음이면 행을 만듦
    @Transactional
    public StoreKitchenEntity changeMode(Long storeId, KitchenMode mode, LocalDateTime now) {
        StoreKitchenEntity kitchen = kitchens.findById(storeId).orElseGet(() -> StoreKitchenEntity.of(storeId));
        kitchen.changeMode(mode, now);
        return kitchens.save(kitchen);   // 새 행이면 merge → 돌려받은 객체를 씀
    }
}
