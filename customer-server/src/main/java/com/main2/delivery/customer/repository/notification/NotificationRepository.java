package com.main2.delivery.customer.repository.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.NotificationEntity;

// 알림 저장·조회 (목록 조회 메서드는 다음 단계에서 추가)
public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {
}