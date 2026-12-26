package com.main2.delivery.owner.repository.kitchen;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingStoreModelEntity;

// 매장별 조리 시간 모델 학습 기록 (DUDU-116 매장별 학습, V34)
public interface CookingStoreModelRepository extends JpaRepository<CookingStoreModelEntity, Long> {

    // 이 매장이 지금 쓰는 매장 모델 (매장·source 별 1개)
    @Query("select m from CookingStoreModelEntity m where m.storeId = :storeId and m.source = :source"
            + " and m.status = com.main2.delivery.core.entity.CookingModelStatus.ACTIVE")
    Optional<CookingStoreModelEntity> active(@Param("storeId") Long storeId, @Param("source") CookingDataSource source);

    // 이 매장·source 의 최근 학습 기록 (첫 줄의 trained_until 이후가 다음 표본)
    @Query("select m from CookingStoreModelEntity m where m.storeId = :storeId and m.source = :source order by m.id desc")
    List<CookingStoreModelEntity> latest(@Param("storeId") Long storeId, @Param("source") CookingDataSource source,
            Pageable page);
}
