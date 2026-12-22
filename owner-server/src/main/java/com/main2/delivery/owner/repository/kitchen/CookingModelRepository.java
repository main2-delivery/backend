package com.main2.delivery.owner.repository.kitchen;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;

// 조리 시간 모델 재학습 기록 (DUDU-116, V30)
public interface CookingModelRepository extends JpaRepository<CookingModelEntity, Long> {

    // 지금 쓰는 모델 (source 별 1개)
    @Query("select m from CookingModelEntity m where m.source = :source"
            + " and m.status = com.main2.delivery.core.entity.CookingModelStatus.ACTIVE")
    Optional<CookingModelEntity> active(@Param("source") CookingDataSource source);

    // 이 source 의 마지막 재학습 기록 (다음 표본은 이 trained_until 이후)
    @Query("select m from CookingModelEntity m where m.source = :source order by m.id desc")
    List<CookingModelEntity> latest(@Param("source") CookingDataSource source, Pageable page);

    // 최근 재학습 기록 (관리자 화면)
    @Query("select m from CookingModelEntity m order by m.id desc")
    List<CookingModelEntity> recent(Pageable page);
}
