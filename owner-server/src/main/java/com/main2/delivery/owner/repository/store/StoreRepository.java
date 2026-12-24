package com.main2.delivery.owner.repository.store;

import com.main2.delivery.core.entity.StoreEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface StoreRepository extends JpaRepository<StoreEntity, Long> {

    List<StoreEntity> findAllByOwnerIdOrderByIdAsc(Long ownerId);

    // 점주가 있고 업종이 정해진 가게 (관리자 조리 시간 시뮬레이터 가게 목록, DUDU-116)
    @Query("select s from StoreEntity s join fetch s.category where s.owner is not null order by s.id")
    List<StoreEntity> owned();
}
