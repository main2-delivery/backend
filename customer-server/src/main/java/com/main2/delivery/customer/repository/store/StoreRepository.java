package com.main2.delivery.customer.repository.store;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.main2.delivery.core.entity.StoreEntity;

import org.springframework.data.repository.query.Param;

public interface StoreRepository extends JpaRepository<StoreEntity , Long> {
    // 위경도 사각형 안의 가게 (카테고리가 null이면 전체)
    // DUDU-38 이전 방식. 목록 조회는 findInCells 로 바뀌었고, 결과 비교(동등성 테스트)용으로 남겨 둠
    @Query(value = "select * from store "
        + "where lat between :minLat and :maxLat "
        + "and lng between :minLng and :maxLng "
        + "and (:categoryId is null or category_id = :categoryId)", nativeQuery = true)
    List<StoreEntity> findInBox(@Param("minLat") double minLat , @Param("maxLat") double maxLat,
                                @Param("minLng") double minLng, @Param("maxLng") double maxLng,
                                @Param("categoryId") Long categoryId);

    // Geohash 칸 목록 안의 가게 (카테고리가 null이면 전체) (DUDU-38)
    // 칸 이름 인덱스(idx_store_geohash)로 해당 칸만 바로 찾아 읽음
    @Query(value = "select * from store "
        + "where geohash in (:cells) "
        + "and (:categoryId is null or category_id = :categoryId)", nativeQuery = true)
    List<StoreEntity> findInCells(@Param("cells") List<String> cells,
                                  @Param("categoryId") Long categoryId);

    @Query(value = "select max(delivery_radius_m) from store", nativeQuery = true)
    Integer findMaxDeliveryRadius(); 

    // 자동완성 사전: 가게 이름별 개수 (DUDU-40)
    @Query(value = "select store_name as name, count(*) as cnt from store group by store_name", nativeQuery = true)
    List<NameCountRow> findStoreNameCounts();
}