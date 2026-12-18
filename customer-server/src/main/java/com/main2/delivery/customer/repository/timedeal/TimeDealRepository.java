package com.main2.delivery.customer.repository.timedeal;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.main2.delivery.core.entity.TimeDealEntity;

public interface TimeDealRepository extends JpaRepository<TimeDealEntity, Long> {

    // 시간이 겹치는 타임딜 수 (한 번에 하나만 열리게)
    @Query("select count(d) from TimeDealEntity d where d.startsAt < :endsAt and d.endsAt > :startsAt")
    long countOverlap(@Param("startsAt") LocalDateTime startsAt, @Param("endsAt") LocalDateTime endsAt);

    // 아직 안 끝난 타임딜 중 가장 빠른 것 (진행 중 또는 다음 예정)
    Optional<TimeDealEntity> findFirstByEndsAtAfterOrderByStartsAtAsc(LocalDateTime now);

    // 시작 시각이 from~to 사이인 타임딜 (오픈 알림 대상)
    List<TimeDealEntity> findByStartsAtBetween(LocalDateTime from, LocalDateTime to);
}