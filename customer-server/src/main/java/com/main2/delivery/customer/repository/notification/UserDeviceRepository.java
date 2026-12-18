package com.main2.delivery.customer.repository.notification;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.UserDeviceEntity;

public interface UserDeviceRepository extends JpaRepository<UserDeviceEntity, Long> {

    // 토큰으로 기기 찾기 (토큰은 UNIQUE라 최대 한 건)
    Optional<UserDeviceEntity> findByFcmToken(String fcmToken);

    // 고객의 기기 전부
    List<UserDeviceEntity> findByUserId(Long userId);

    // 여러 고객의 기기 전부 (공통 발송: 보낼 수 있는 사람들의 기기를 한 번에)
    List<UserDeviceEntity> findByUserIdIn(Collection<Long> userIds);

    // 토큰으로 기기 지우기 (못 받는 기기 정리, 푸시 발송은 트랜잭션 밖이라 여기서 묶음)
    @Transactional
    void deleteByFcmToken(String fcmToken);
}
