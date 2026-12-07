package com.main2.delivery.customer.repository.review;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.ReviewEntity;

public interface ReviewRepository extends JpaRepository<ReviewEntity, Long> {

    // 여러 가게의 평균 별점과 리뷰 수를 한 번에 조회
    @Query(value = "select store_id as storeId, avg(rating) as ratingAvg, count(*) as reviewCount "
            + "from review where store_id in (:storeIds) group by store_id", nativeQuery = true)
    List<StoreRatingSummary> findRatingSummaries(@Param("storeIds") List<Long> storeIds);

    // 가게 리뷰 최신순 (작성자를 같이 가져와서 N+1 방지)
    @EntityGraph(attributePaths = "user")
    Page<ReviewEntity> findByStoreIdOrderByCreatedAtDescIdDesc(Long storeId, Pageable pageable);

    // 이 주문에 리뷰가 이미 있는지
    boolean existsByOrderId(Long orderId);

    // 내 리뷰 하나 (남의 리뷰면 비어 있음)
    Optional<ReviewEntity> findByIdAndUserId(Long id, Long userId);

    // 내 리뷰 최신순 (가게를 같이 가져와서 가게 이름 조회 N+1 방지)
    @EntityGraph(attributePaths = "store")
    Page<ReviewEntity> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);
}