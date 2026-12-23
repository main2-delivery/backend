package com.main2.delivery.owner.repository.kitchen;

import com.main2.delivery.core.entity.StoreKitchenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

// 가게 바쁨 모드 (DUDU-117). 줄이 없으면 꺼짐으로 봄
public interface StoreKitchenRepository extends JpaRepository<StoreKitchenEntity, Long> {
}
