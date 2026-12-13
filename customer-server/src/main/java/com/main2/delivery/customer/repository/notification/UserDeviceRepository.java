package com.main2.delivery.customer.repository.notification;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.main2.delivery.core.entity.UserDeviceEntity;

public interface UserDeviceRepository extends JpaRepository<UserDeviceEntity, Long> {

    // 토큰으로 기기 찾기 (토큰은 UNIQUE라 최대 한 건)
    Optional<UserDeviceEntity> findByFcmToken(String fcmToken);

    // 고객의 기기 전부 (3단계 푸시 발송에서 사용)
    List<UserDeviceEntity> findByUserId(Long userId);
}