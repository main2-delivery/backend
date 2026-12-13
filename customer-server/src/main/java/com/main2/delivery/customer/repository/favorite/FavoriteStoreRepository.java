package com.main2.delivery.customer.repository.favorite;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.FavoriteStoreEntity;

public interface FavoriteStoreRepository extends JpaRepository<FavoriteStoreEntity, Long> {
    // 내 찜 목록 최신순 (가게·카테고리를 같이 가져와서 N+1 방지)
    @EntityGraph(attributePaths = {"store", "store.category"})
    List<FavoriteStoreEntity> findByUserIdOrderByCreatedAtDesc(Long userId);

    // 찜하기: 이미 있으면 UNIQUE(user_id, store_id)에 걸려 아무것도 안 함 → 동시에 와도 1건, 에러 없음
    @Modifying
    @Query(value = "INSERT IGNORE INTO favorite_store (user_id, store_id, created_at) VALUES (:userId, :storeId, NOW())",
            nativeQuery = true)
    int insertIgnore(@Param("userId") Long userId, @Param("storeId") Long storeId);

    // 찜 해제 (없으면 0건)
    @Modifying
    @Query("DELETE FROM FavoriteStoreEntity f WHERE f.user.id = :userId AND f.store.id = :storeId")
    int deleteMine(@Param("userId") Long userId, @Param("storeId") Long storeId);
}