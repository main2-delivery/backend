package com.main2.delivery.customer.service.auth;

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
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.auth.CustomerLoginRequest;
import com.main2.delivery.customer.repository.auth.RefreshTokenRedisRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

// DB·Redis 없이 돌리는 테스트 (저장소는 가짜, BCrypt·JWT는 진짜)
@ExtendWith(MockitoExtension.class)
class CustomerLoginServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    RefreshTokenRedisRepository refreshTokenRepository;

    PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    JwtTokenProvider jwtTokenProvider = new JwtTokenProvider("customer-test-secret-0123456789-abcdef",
            Role.CUSTOMER, Duration.ofMinutes(30), Duration.ofDays(14));
    CustomerLoginService service;

    @BeforeEach
    void setUp() {
        service = new CustomerLoginService(userRepository, passwordEncoder, jwtTokenProvider, refreshTokenRepository);
    }

    private UserEntity user(String status) {
        UserEntity user = UserEntity.builder()
                .loginId("hungrypanda")
                .phone("01012345678")
                .passwordHash(passwordEncoder.encode("panda123!"))
                .name("홍길동")
                .nickname("배고픈판다")
                .build();
        ReflectionTestUtils.setField(user, "id", 1L);   // 원래는 DB가 넣어 주는 번호
        user.setStatus(status);                          // 원래는 DB 기본값 ACTIVE
        return user;
    }

    private CustomerLoginRequest request(String loginId, String password) {
        CustomerLoginRequest req = new CustomerLoginRequest();
        req.setLoginId(loginId);
        req.setPassword(password);
        return req;
    }

    @Test
    @DisplayName("로그인하면 토큰 두 개가 나오고, 리프레시 번호가 Redis에 14일로 저장된다")
    void login_success() {
        given(userRepository.findByLoginId("hungrypanda")).willReturn(Optional.of(user("ACTIVE")));

        IssuedTokens tokens = service.login(request("hungrypanda", "panda123!"));

        assertThat(tokens.getId()).isEqualTo(1L);
        Jwt access = jwtTokenProvider.decode(tokens.getAccessToken());
        assertThat(access.getSubject()).isEqualTo("1");
        assertThat(access.getClaimAsString(JwtTokenProvider.TYPE_CLAIM)).isEqualTo(JwtTokenProvider.ACCESS);

        Jwt refresh = jwtTokenProvider.decode(tokens.getRefreshToken());
        verify(refreshTokenRepository).save(refresh.getId(), 1L, Duration.ofDays(14));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401 AUTH_LOGIN_FAILED, 토큰을 만들지 않는다")
    void login_wrongPassword() {
        given(userRepository.findByLoginId("hungrypanda")).willReturn(Optional.of(user("ACTIVE")));

        assertThatThrownBy(() -> service.login(request("hungrypanda", "wrong123!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    @Test
    @DisplayName("없는 아이디도 비밀번호 틀림과 같은 401 AUTH_LOGIN_FAILED")
    void login_unknownLoginId() {
        given(userRepository.findByLoginId("nobody")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(request("nobody", "panda123!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    @Test
    @DisplayName("탈퇴한 회원은 비밀번호가 맞아도 401 AUTH_LOGIN_FAILED")
    void login_withdrawnUser() {
        given(userRepository.findByLoginId("hungrypanda")).willReturn(Optional.of(user("WITHDRAWN")));

        assertThatThrownBy(() -> service.login(request("hungrypanda", "panda123!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }
}