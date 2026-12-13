package com.main2.delivery.owner.repository.store;

import com.main2.delivery.core.entity.StoreClosureEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// 임시 휴무 (DUDU-98)
public interface StoreClosureRepository extends JpaRepository<StoreClosureEntity, Long> {

    // 이 가게의 휴무 한 건 (다른 가게 휴무 번호면 없음 → 404)
    Optional<StoreClosureEntity> findByIdAndStoreId(Long id, Long storeId);

    // 지금·앞으로 휴무 목록: 아직 안 끝난 것(끝 > 지금), 시작 순
    @Query("select c from StoreClosureEntity c where c.store.id = :storeId and c.endAt > :now order by c.startAt")
    List<StoreClosureEntity> findUpcoming(@Param("storeId") Long storeId,
                                          @Param("now") LocalDateTime now);

    // 지금 휴무 중인 것: 시작 <= 지금 < 끝 (겹치는 휴무를 막으므로 많아야 1개)
    @Query("select c from StoreClosureEntity c where c.store.id = :storeId and c.startAt <= :now and c.endAt > :now")
    Optional<StoreClosureEntity> findActive(@Param("storeId") Long storeId,
                                            @Param("now") LocalDateTime now);

    // 새 휴무(startAt ~ endAt)와 겹치는 휴무가 있는지: 기존 시작 < 새 끝 그리고 기존 끝 > 새 시작
    @Query("select case when count(c) > 0 then true else false end from StoreClosureEntity c where c.store.id = :storeId and c.startAt < :endAt and c.endAt > :startAt")
    boolean existsOverlap(@Param("storeId") Long storeId,
                          @Param("startAt") LocalDateTime startAt,
                          @Param("endAt") LocalDateTime endAt);
}
