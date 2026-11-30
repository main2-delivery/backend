package com.main2.delivery.owner.service.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.common.type.Role;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.owner.dto.auth.OwnerLoginRequest;
import com.main2.delivery.owner.repository.auth.RefreshTokenRedisRepository;
import com.main2.delivery.owner.repository.owner.OwnerRepository;

// DB·Redis 없이 돌리는 테스트 (저장소는 가짜, BCrypt·JWT는 진짜)
@ExtendWith(MockitoExtension.class)
class OwnerLoginServiceTest {

    @Mock
    OwnerRepository ownerRepository;

    @Mock
    RefreshTokenRedisRepository refreshTokenRepository;

    PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    JwtTokenProvider jwtTokenProvider = new JwtTokenProvider("owner-test-secret-0123456789-abcdefghij",
            Role.OWNER, Duration.ofMinutes(30), Duration.ofDays(7));
    OwnerLoginService service;

    @BeforeEach
    void setUp() {
        service = new OwnerLoginService(ownerRepository, passwordEncoder, jwtTokenProvider, refreshTokenRepository);
    }

    private OwnerEntity owner(String status) {
        OwnerEntity owner = OwnerEntity.builder()
                .loginId("chickenboss")
                .phone("01098765432")
                .passwordHash(passwordEncoder.encode("boss123!"))
                .name("김사장")
                .build();
        ReflectionTestUtils.setField(owner, "id", 7L); // 원래는 DB가 넣어 주는 번호
        owner.setStatus(status); // 원래는 DB 기본값 ACTIVE
        return owner;
    }

    private OwnerLoginRequest request(String loginId, String password) {
        OwnerLoginRequest req = new OwnerLoginRequest();
        req.setLoginId(loginId);
        req.setPassword(password);
        return req;
    }

    @Test
    @DisplayName("로그인하면 OWNER 토큰 두 개가 나오고, 리프레시 번호가 Redis에 7일로 저장된다")
    void login_success() {
        given(ownerRepository.findByLoginId("chickenboss")).willReturn(Optional.of(owner("ACTIVE")));

        IssuedTokens tokens = service.login(request("chickenboss", "boss123!"));

        assertThat(tokens.getId()).isEqualTo(7L);
        Jwt access = jwtTokenProvider.decode(tokens.getAccessToken());
        assertThat(access.getSubject()).isEqualTo("7");
        assertThat(access.getClaimAsString(JwtTokenProvider.ROLE_CLAIM)).isEqualTo("OWNER");

        Jwt refresh = jwtTokenProvider.decode(tokens.getRefreshToken());
        verify(refreshTokenRepository).save(refresh.getId(), 7L, Duration.ofDays(7));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401 AUTH_LOGIN_FAILED, 토큰을 만들지 않는다")
    void login_wrongPassword() {
        given(ownerRepository.findByLoginId("chickenboss")).willReturn(Optional.of(owner("ACTIVE")));

        assertThatThrownBy(() -> service.login(request("chickenboss", "wrong123!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    @Test
    @DisplayName("없는 아이디도 비밀번호 틀림과 같은 401 AUTH_LOGIN_FAILED")
    void login_unknownLoginId() {
        given(ownerRepository.findByLoginId("nobody")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(request("nobody", "boss123!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    @Test
    @DisplayName("탈퇴한 업주는 비밀번호가 맞아도 401 AUTH_LOGIN_FAILED")
    void login_withdrawnOwner() {
        given(ownerRepository.findByLoginId("chickenboss")).willReturn(Optional.of(owner("WITHDRAWN")));

        assertThatThrownBy(() -> service.login(request("chickenboss", "boss123!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }
}