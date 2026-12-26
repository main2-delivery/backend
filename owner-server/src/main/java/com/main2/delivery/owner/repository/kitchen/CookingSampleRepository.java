package com.main2.delivery.owner.repository.kitchen;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.OrderEntity;

// 재학습 표본 조회 (DUDU-116, V30). 읽기 전용
// 표본 = 예측 입력(features)이 남아 있고 점주가 조리 완료를 누른 주문
// 정답(가상 분) = (조리 완료 - 접수) × 접수 순간 배속. 배속 [low, high] 로 실제(1)·시연(>1) 구분
public interface CookingSampleRepository extends Repository<OrderEntity, Long> {

    String FROM = " from orders o join cooking_prediction cp on cp.order_id = o.order_id"
            + " where cp.features is not null and o.accepted_at is not null and o.cooked_at > :after"
            + " and coalesce(cp.sim_speed, 1) between :low and :high"
            + " and timestampdiff(microsecond, o.accepted_at, o.cooked_at) / 60000000 * coalesce(cp.sim_speed, 1) between 0.5 and 240";

    // 마지막 재학습 이후 완료분, 오래된 순 (앞쪽 학습·뒤쪽 검증으로 나눔)
    @Query(value = "select cast(cp.features as char) as features,"
            + " timestampdiff(microsecond, o.accepted_at, o.cooked_at) / 60000000 * coalesce(cp.sim_speed, 1) as minutes,"
            + " o.cooked_at as cookedAt" + FROM + " order by o.cooked_at asc limit :size", nativeQuery = true)
    List<Sample> samples(@Param("after") LocalDateTime after, @Param("low") double low, @Param("high") double high,
            @Param("size") int size);

    @Query(value = "select count(*)" + FROM, nativeQuery = true)
    long countSamples(@Param("after") LocalDateTime after, @Param("low") double low, @Param("high") double high);

    // 매장별 학습 표본 (DUDU-116 매장별 학습): 위 조건 + 이 매장 + 점주가 직접 접수(MANUAL) + 정상 완료(취소·거절 X)
    // 자동 접수, 관리자 시뮬레이터(주문을 만들지 않음), 관리자 합성 재학습(주문을 만들지 않음)은 자연히 빠짐
    String STORE = FROM + " and o.store_id = :storeId and cp.store_id = :storeId and cp.accepted_kind = 'MANUAL'"
            + " and o.status in ('COOKED', 'DELIVERING', 'DELIVERED') and o.canceled_at is null";

    // 마지막 매장 학습 이후 완료분 중 최근 :size 건 (최신순으로 받아 서비스에서 오래된 순으로 뒤집음)
    @Query(value = "select cast(cp.features as char) as features,"
            + " timestampdiff(microsecond, o.accepted_at, o.cooked_at) / 60000000 * coalesce(cp.sim_speed, 1) as minutes,"
            + " o.cooked_at as cookedAt" + STORE + " order by o.cooked_at desc, o.order_id desc limit :size",
            nativeQuery = true)
    List<Sample> storeSamples(@Param("storeId") Long storeId, @Param("after") LocalDateTime after,
            @Param("low") double low, @Param("high") double high, @Param("size") int size);

    @Query(value = "select count(*)" + STORE, nativeQuery = true)
    long countStoreSamples(@Param("storeId") Long storeId, @Param("after") LocalDateTime after,
            @Param("low") double low, @Param("high") double high);

    // 학습 후보 매장: 지금까지 유효 표본이 :minimum 건 이상인 매장 (매장마다 마지막 학습 이후 건수는 서비스가 다시 셈)
    @Query(value = "select o.store_id" + FROM + " and cp.store_id = o.store_id and cp.accepted_kind = 'MANUAL'"
            + " and o.status in ('COOKED', 'DELIVERING', 'DELIVERED') and o.canceled_at is null"
            + " group by o.store_id having count(*) >= :minimum", nativeQuery = true)
    List<Long> storesWithSamples(@Param("after") LocalDateTime after, @Param("low") double low,
            @Param("high") double high, @Param("minimum") long minimum);

    // 네이티브 결과 (features: JSON 문자열, cookedAt: 드라이버에 따라 Timestamp/LocalDateTime)
    interface Sample {
        String getFeatures();

        Number getMinutes();

        Object getCookedAt();
    }
}
