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

    // 네이티브 결과 (features: JSON 문자열, cookedAt: 드라이버에 따라 Timestamp/LocalDateTime)
    interface Sample {
        String getFeatures();

        Number getMinutes();

        Object getCookedAt();
    }
}
