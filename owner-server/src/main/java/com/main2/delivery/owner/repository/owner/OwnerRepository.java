package com.main2.delivery.owner.repository.owner;

import java.util.Optional;

import com.main2.delivery.core.entity.OwnerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OwnerRepository extends JpaRepository<OwnerEntity, Long> {

    // 가입 전 중복 확인
    boolean existsByLoginId(String loginId);

    boolean existsByPhone(String phone);

    // 로그인 
    Optional<OwnerEntity> findByLoginId(String loginId);

    // 관리자 화면 접근 확인 (#53)
    boolean existsByIdAndAdminTrue(Long id);
}
