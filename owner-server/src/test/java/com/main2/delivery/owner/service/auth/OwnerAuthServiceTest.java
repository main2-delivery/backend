package com.main2.delivery.owner.service.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.owner.dto.auth.OwnerSignupRequest;
import com.main2.delivery.owner.repository.owner.OwnerRepository;

// DB 없이 돌리는 테스트 (리포지토리는 가짜, 암호화는 진짜 BCrypt)
@ExtendWith(MockitoExtension.class)
class OwnerAuthServiceTest {

    @Mock
    OwnerRepository ownerRepository;

    PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    OwnerAuthService service;

    @BeforeEach
    void setUp() {
        service = new OwnerAuthService(ownerRepository, passwordEncoder);
    }

    private OwnerSignupRequest request(String loginId, String phone) {
        OwnerSignupRequest req = new OwnerSignupRequest();
        req.setLoginId(loginId);
        req.setPassword("panda123!");
        req.setPhone(phone);
        req.setName("김사장");
        return req;
    }

    @Test
    @DisplayName("가입하면 비밀번호는 BCrypt로, 번호는 숫자만 저장된다")
    void signUp_hashesPasswordAndKeepsDigitsOnly() {
        service.signUp(request("chickenboss", "010-1234-5678"));

        ArgumentCaptor<OwnerEntity> captor = ArgumentCaptor.forClass(OwnerEntity.class);
        verify(ownerRepository).saveAndFlush(captor.capture());
        OwnerEntity saved = captor.getValue();
        assertThat(saved.getPhone()).isEqualTo("01012345678");
        assertThat(saved.getPasswordHash()).isNotEqualTo("panda123!");
        assertThat(passwordEncoder.matches("panda123!", saved.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("이미 있는 아이디면 409 AUTH_LOGIN_ID_DUPLICATED, 저장하지 않는다")
    void signUp_duplicateLoginId() {
        given(ownerRepository.existsByLoginId("chickenboss")).willReturn(true);

        assertThatThrownBy(() -> service.signUp(request("chickenboss", "01012345678")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_ID_DUPLICATED);
        verify(ownerRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("이미 가입된 번호면 409 AUTH_PHONE_DUPLICATED (하이픈이 있어도 같은 번호)")
    void signUp_duplicatePhone() {
        given(ownerRepository.existsByPhone("01012345678")).willReturn(true);

        assertThatThrownBy(() -> service.signUp(request("newboss", "010-1234-5678")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_PHONE_DUPLICATED);
    }

    @Test
    @DisplayName("휴대전화 형식이 아니면 400 AUTH_INVALID_PHONE")
    void signUp_invalidPhone() {
        assertThatThrownBy(() -> service.signUp(request("chickenboss", "02-123-4567")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_INVALID_PHONE);
    }

    @Test
    @DisplayName("동시에 같은 번호로 가입해 DB UNIQUE에 막히면 409 AUTH_PHONE_DUPLICATED")
    void signUp_concurrentDuplicatePhone() {
        given(ownerRepository.saveAndFlush(any()))
                .willThrow(new DataIntegrityViolationException(
                        "Duplicate entry '01012345678' for key 'owner.uk_owner_phone'"));

        assertThatThrownBy(() -> service.signUp(request("chickenboss", "01012345678")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_PHONE_DUPLICATED);
    }
}