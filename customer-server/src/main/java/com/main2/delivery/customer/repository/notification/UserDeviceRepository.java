package com.main2.delivery.customer.repository.notification;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.UserDeviceEntity;

public interface UserDeviceRepository extends JpaRepository<UserDeviceEntity, Long> {

    // 토큰으로 기기 찾기 (토큰은 UNIQUE라 최대 한 건)
    Optional<UserDeviceEntity> findByFcmToken(String fcmToken);

    // 고객의 기기 전부
    List<UserDeviceEntity> findByUserId(Long userId);

    // 여러 고객의 기기 전부 (공통 발송: 보낼 수 있는 사람들의 기기를 한 번에)
    List<UserDeviceEntity> findByUserIdIn(Collection<Long> userIds);

    // 토큰으로 기기 지우기 (한 건)
    @Transactional
    void deleteByFcmToken(String fcmToken);

    // 못 받는 기기 여러 대를 DELETE 한 번으로 지움 → 지운 줄 수를 돌려줌
    // 메서드 이름으로 만드는 deleteBy...In 은 "하나씩 조회 → 하나씩 DELETE"라서 100대면 쿼리 200번이 나감
    // 그래서 @Query로 DELETE 문을 직접 써서 1번에 끝냄
    // @Modifying = "이 쿼리는 조회가 아니라 바꾸는(지우는) 쿼리"라는 표시 (안 붙이면 에러)
    // :tokens = 아래 @Param("tokens")로 넘긴 리스트가 들어가는 자리
    @Transactional
    @Modifying
    @Query("delete from UserDeviceEntity d where d.fcmToken in :tokens")
    int deleteTokens(@Param("tokens") Collection<String> tokens);
}