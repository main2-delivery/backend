package com.main2.delivery.owner.service.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.util.PhoneNumber;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.owner.dto.auth.OwnerSignupRequest;
import com.main2.delivery.owner.dto.auth.OwnerSignupResponse;
import com.main2.delivery.owner.repository.owner.OwnerRepository;
import com.main2.delivery.owner.dto.auth.OwnerMeResponse;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OwnerAuthService {

    private final OwnerRepository ownerRepository;
    private final PasswordEncoder passwordEncoder;

    // 회원가입 (같은 번호로 고객 계정이 있어도 업주 계정은 따로 만들 수 있음: 테이블이 다름)
    @Transactional
    public OwnerSignupResponse signUp(OwnerSignupRequest req) {
        String phone = PhoneNumber.normalize(req.getPhone());
        if (phone == null) {
            throw new BusinessException(AuthErrorCode.AUTH_INVALID_PHONE);
        }
        if (ownerRepository.existsByLoginId(req.getLoginId())) {
            throw new BusinessException(AuthErrorCode.AUTH_LOGIN_ID_DUPLICATED);
        }
        if (ownerRepository.existsByPhone(phone)) {
            throw new BusinessException(AuthErrorCode.AUTH_PHONE_DUPLICATED);
        }

        OwnerEntity owner = OwnerEntity.builder()
                .loginId(req.getLoginId())
                .phone(phone)
                .passwordHash(passwordEncoder.encode(req.getPassword())) // 원문은 저장하지 않음
                .name(req.getName().trim())
                .build();

        try {
            ownerRepository.saveAndFlush(owner); // UNIQUE 위반을 여기서 바로 확인
        } catch (DataIntegrityViolationException e) {
            // 같은 아이디·번호로 '동시에' 가입: 위 검사를 모두 통과하고 DB UNIQUE에서 막힘
            throw new BusinessException(duplicateCode(e));
        }
        return new OwnerSignupResponse(owner.getId());
    }

    // 내 정보: 토큰의 업주가 없거나 탈퇴했으면 401 (토큰은 살아 있어도 다시 로그인하게)
    @Transactional(readOnly = true)
    public OwnerMeResponse me(Long ownerId){
        OwnerEntity owner = ownerRepository.findById(ownerId).orElse(null);
        if(owner == null || !"ACTIVE".equals(owner.getStatus())){
            throw new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID);
        }
        return new OwnerMeResponse(owner);
    }

    // 어느 UNIQUE에 걸렸는지 (V0: uk_owner_phone, V2: uk_owner_login_id)
    private AuthErrorCode duplicateCode(DataIntegrityViolationException e) {
        String message = String.valueOf(e.getMostSpecificCause().getMessage());
        if (message.contains("uk_owner_phone")) {
            return AuthErrorCode.AUTH_PHONE_DUPLICATED;
        }
        return AuthErrorCode.AUTH_LOGIN_ID_DUPLICATED;
    }
}