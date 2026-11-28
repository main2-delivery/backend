package com.main2.delivery.common.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import com.main2.delivery.common.type.Role;

class JwtTokenProviderTest {

    private static final String CUSTOMER_SECRET = "customer-test-secret-0123456789-abcdef";
    private static final String OWNER_SECRET = "owner-test-secret-0123456789-abcdefghij";

    private final JwtTokenProvider customer = new JwtTokenProvider(CUSTOMER_SECRET, Role.CUSTOMER,
            Duration.ofMinutes(30), Duration.ofDays(14));
    private final JwtTokenProvider owner = new JwtTokenProvider(OWNER_SECRET, Role.OWNER, Duration.ofMinutes(30),
            Duration.ofDays(14));

    @Test
    @DisplayName("만든 액세스 토큰을 읽으면 id·역할·종류가 그대로 나온다")
    void accessToken_roundTrip() {
        Jwt jwt = customer.decode(customer.createAccessToken(5L));

        assertThat(jwt.getSubject()).isEqualTo("5");
        assertThat(jwt.getClaimAsString(JwtTokenProvider.ROLE_CLAIM)).isEqualTo("CUSTOMER");
        assertThat(jwt.getClaimAsString(JwtTokenProvider.TYPE_CLAIM)).isEqualTo(JwtTokenProvider.ACCESS);
        assertThat(jwt.getId()).isNull();
    }

    @Test
    @DisplayName("리프레시 토큰에는 종류 refresh와 토큰 번호(jti)가 들어간다")
    void refreshToken_hasTokenId() {
        Jwt jwt = customer.decode(customer.createRefreshToken(5L, "token-1"));

        assertThat(jwt.getClaimAsString(JwtTokenProvider.TYPE_CLAIM)).isEqualTo(JwtTokenProvider.REFRESH);
        assertThat(jwt.getId()).isEqualTo("token-1");
    }

    @Test
    @DisplayName("고객 토큰을 업주 키로 검사하면 서명이 맞지 않아 실패한다")
    void customerToken_rejectedByOwnerKey() {
        String token = customer.createAccessToken(5L);

        assertThatThrownBy(() -> owner.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("만료된 토큰은 실패한다")
    void expiredToken_rejected() {
        // 1시간 전 시계로 발급 → 발급 1시간 전, 만료 30분 전 (검사의 60초 여유보다 한참 지남)
        Clock oneHourAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        JwtTokenProvider past = new JwtTokenProvider(CUSTOMER_SECRET, Role.CUSTOMER, Duration.ofMinutes(30),
                Duration.ofDays(14), oneHourAgo);
        String token = past.createAccessToken(5L);

        assertThatThrownBy(() -> customer.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("한 글자라도 바뀐 토큰은 실패한다")
    void tamperedToken_rejected() {
        String token = customer.createAccessToken(5L);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> customer.decode(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("키가 32바이트보다 짧으면 만들 때 바로 실패한다")
    void shortSecret_failsFast() {
        assertThatThrownBy(
                () -> new JwtTokenProvider("short", Role.CUSTOMER, Duration.ofMinutes(30), Duration.ofDays(14)))
                .isInstanceOf(IllegalStateException.class);
    }
}