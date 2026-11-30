package com.main2.delivery.owner.service.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.common.type.Role;
import com.main2.delivery.owner.repository.auth.RefreshTokenRedisRepository;

// TDD: 구현보다 먼저 작성한 업주 재발급·로그아웃 규칙 (Redis는 가짜, JWT는 진짜)
@ExtendWith(MockitoExtension.class)
class OwnerTokenServiceTest {

    private static final String SECRET = "owner-test-secret-0123456789-abcdefghij";

    @Mock
    RefreshTokenRedisRepository refreshTokenRepository;

    JwtTokenProvider jwtTokenProvider = new JwtTokenProvider(SECRET, Role.OWNER,
            Duration.ofMinutes(30), Duration.ofDays(7));
    OwnerTokenService service;

    // 다른 서버(고객) 키로 만든 토큰
    JwtTokenProvider customer = new JwtTokenProvider("customer-test-secret-0123456789-abcdef", Role.CUSTOMER,
            Duration.ofMinutes(30), Duration.ofDays(14));

    @BeforeEach
    void setUp() {
        service = new OwnerTokenService(jwtTokenProvider, refreshTokenRepository);
    }

    @Test
    @DisplayName("정상 리프레시면 새 OWNER 토큰 두 개가 나오고, 예전 번호는 소비되고 새 번호가 7일로 저장된다")
    void refresh_success() {
        String oldRefresh = jwtTokenProvider.createRefreshToken(7L, "old-jti");
        given(refreshTokenRepository.consume("old-jti")).willReturn(7L);

        IssuedTokens tokens = service.refresh(oldRefresh);

        assertThat(tokens.getId()).isEqualTo(7L);

        Jwt access = jwtTokenProvider.decode(tokens.getAccessToken());
        assertThat(access.getSubject()).isEqualTo("7");
        assertThat(access.getClaimAsString(JwtTokenProvider.ROLE_CLAIM)).isEqualTo("OWNER");

        Jwt newRefresh = jwtTokenProvider.decode(tokens.getRefreshToken());
        assertThat(newRefresh.getId()).isNotEqualTo("old-jti");
        verify(refreshTokenRepository).save(newRefresh.getId(), 7L, Duration.ofDays(7));
    }

    @Test
    @DisplayName("이미 쓴(또는 로그아웃한) 리프레시면 AUTH_REFRESH_INVALID, 새 토큰을 만들지 않는다")
    void refresh_alreadyUsed() {
        String usedRefresh = jwtTokenProvider.createRefreshToken(7L, "used-jti");
        given(refreshTokenRepository.consume("used-jti")).willReturn(null);

        assertThatThrownBy(() -> service.refresh(usedRefresh))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    @Test
    @DisplayName("Redis에 적힌 업주와 토큰의 업주가 다르면 AUTH_REFRESH_INVALID")
    void refresh_ownerMismatch() {
        String refresh = jwtTokenProvider.createRefreshToken(7L, "jti-1");
        given(refreshTokenRepository.consume("jti-1")).willReturn(9L);

        assertThatThrownBy(() -> service.refresh(refresh))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    @Test
    @DisplayName("액세스 토큰을 넣으면 AUTH_REFRESH_INVALID, Redis 번호를 건드리지도 않는다")
    void refresh_accessTokenGiven() {
        String access = jwtTokenProvider.createAccessToken(7L);

        assertThatThrownBy(() -> service.refresh(access))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
        verify(refreshTokenRepository, never()).consume(any());
    }

    @Test
    @DisplayName("고객 키로 서명된 리프레시면 AUTH_REFRESH_INVALID, Redis를 건드리지 않는다")
    void refresh_customerToken() {
        String customerRefresh = customer.createRefreshToken(7L, "customer-jti");

        assertThatThrownBy(() -> service.refresh(customerRefresh))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
        verify(refreshTokenRepository, never()).consume(any());
    }

    @Test
    @DisplayName("리프레시 쿠키가 없거나 비어 있으면 AUTH_REFRESH_INVALID")
    void refresh_missing() {
        assertThatThrownBy(() -> service.refresh(null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
        assertThatThrownBy(() -> service.refresh("  "))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
        verify(refreshTokenRepository, never()).consume(any());
    }

    @Test
    @DisplayName("로그아웃: 정상 리프레시면 그 번호를 Redis에서 지운다")
    void logout_deletesTokenId() {
        String refresh = jwtTokenProvider.createRefreshToken(7L, "jti-1");

        service.logout(refresh);

        verify(refreshTokenRepository).delete("jti-1");
    }

    @Test
    @DisplayName("로그아웃: 토큰이 없거나 이상해도 예외 없이 끝나고, Redis는 건드리지 않는다")
    void logout_invalidToken_noError() {
        assertThatCode(() -> service.logout(null)).doesNotThrowAnyException();
        assertThatCode(() -> service.logout("  ")).doesNotThrowAnyException();
        assertThatCode(() -> service.logout(jwtTokenProvider.createAccessToken(7L))).doesNotThrowAnyException();
        assertThatCode(() -> service.logout(customer.createRefreshToken(7L, "customer-jti")))
                .doesNotThrowAnyException();

        verify(refreshTokenRepository, never()).delete(anyString());
    }
}