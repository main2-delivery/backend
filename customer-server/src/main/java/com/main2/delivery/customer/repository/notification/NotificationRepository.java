package com.main2.delivery.customer.repository.notification;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.NotificationEntity;

public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {

    // 내 알림 목록 (최신순, 페이지)
    Page<NotificationEntity> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    // 내 알림 한 건 (남의 알림은 못 찾음)
    Optional<NotificationEntity> findByIdAndUserId(Long id, Long userId);

    // 안 읽은 알림 개수 (앱 종 아이콘 숫자)
    long countByUserIdAndReadFalse(Long userId);

    // 같은 이벤트로 이미 만든 알림이 있는지 (리뷰 요청을 두 번 보내지 않게)
    boolean existsByEventId(String eventId);
}
