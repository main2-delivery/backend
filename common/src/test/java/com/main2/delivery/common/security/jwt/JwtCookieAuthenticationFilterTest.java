package com.main2.delivery.common.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.common.type.Role;

import jakarta.servlet.http.Cookie;

// 서버 없이 가짜 요청·응답으로 필터만 돌려 보는 테스트
class JwtCookieAuthenticationFilterTest {

    private static final String CUSTOMER_SECRET = "customer-test-secret-0123456789-abcdef";
    private static final String OWNER_SECRET = "owner-test-secret-0123456789-abcdefghij";

    private final JwtTokenProvider customer = new JwtTokenProvider(CUSTOMER_SECRET, Role.CUSTOMER,
            Duration.ofMinutes(30), Duration.ofDays(14));
    private final JwtTokenProvider owner = new JwtTokenProvider(OWNER_SECRET, Role.OWNER,
            Duration.ofMinutes(30), Duration.ofDays(7));

    // 고객 서버에 붙은 필터라고 가정
    private final JwtCookieAuthenticationFilter filter = new JwtCookieAuthenticationFilter(customer);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext(); // 테스트끼리 보관함이 섞이지 않게
    }

    private MockHttpServletRequest request(String accessToken) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/customer/orders");
        if (accessToken != null) {
            request.setCookies(new Cookie(AuthCookies.ACCESS_COOKIE, accessToken));
        }
        return request;
    }

    private MockFilterChain run(MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }

    private Authentication currentAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    @Test
    @DisplayName("정상 액세스 쿠키면 LoginUser가 들어가고 다음 필터로 넘어간다")
    void validToken_setsLoginUser() throws Exception {
        MockFilterChain chain = run(request(customer.createAccessToken(5L)));

        assertThat(currentAuthentication().getPrincipal()).isEqualTo(new LoginUser(5L, Role.CUSTOMER));
        assertThat(currentAuthentication().getAuthorities().iterator().next().getAuthority())
                .isEqualTo("ROLE_CUSTOMER");
        assertThat(chain.getRequest()).isNotNull(); // 다음으로 넘어갔다는 뜻
    }

    @Test
    @DisplayName("쿠키가 없으면 아무것도 넣지 않고 그냥 통과한다")
    void noCookie_passesThrough() throws Exception {
        MockHttpServletRequest request = request(null);
        MockFilterChain chain = run(request);

        assertThat(currentAuthentication()).isNull();
        assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ERROR_ATTRIBUTE)).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    @DisplayName("만료된 토큰이면 사용자를 넣지 않고 AUTH_TOKEN_EXPIRED를 메모한다")
    void expiredToken_marksExpired() throws Exception {
        Clock oneHourAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        JwtTokenProvider past = new JwtTokenProvider(CUSTOMER_SECRET, Role.CUSTOMER,
                Duration.ofMinutes(30), Duration.ofDays(14), oneHourAgo);
        MockHttpServletRequest request = request(past.createAccessToken(5L));

        MockFilterChain chain = run(request);

        assertThat(currentAuthentication()).isNull();
        assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ERROR_ATTRIBUTE))
                .isEqualTo(AuthErrorCode.AUTH_TOKEN_EXPIRED);
        assertThat(chain.getRequest()).isNotNull(); // 막지 않고 넘김 (막는 건 PR C)
    }

    @Test
    @DisplayName("리프레시 토큰을 액세스 쿠키에 넣으면 AUTH_TOKEN_INVALID")
    void refreshTokenInAccessCookie_marksInvalid() throws Exception {
        MockHttpServletRequest request = request(customer.createRefreshToken(5L, "token-1"));

        run(request);

        assertThat(currentAuthentication()).isNull();
        assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ERROR_ATTRIBUTE))
                .isEqualTo(AuthErrorCode.AUTH_TOKEN_INVALID);
    }

    @Test
    @DisplayName("업주 토큰을 고객 서버에 보내면 서명이 안 맞아 AUTH_TOKEN_INVALID")
    void otherServerToken_marksInvalid() throws Exception {
        MockHttpServletRequest request = request(owner.createAccessToken(5L));

        run(request);

        assertThat(currentAuthentication()).isNull();
        assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ERROR_ATTRIBUTE))
                .isEqualTo(AuthErrorCode.AUTH_TOKEN_INVALID);
    }

    @Test
    @DisplayName("한 글자라도 바뀐 토큰이면 AUTH_TOKEN_INVALID")
    void tamperedToken_marksInvalid() throws Exception {
        String token = customer.createAccessToken(5L);
        MockHttpServletRequest request = request(token.substring(0, token.length() - 2) + "xx");

        run(request);

        assertThat(currentAuthentication()).isNull();
        assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ERROR_ATTRIBUTE))
                .isEqualTo(AuthErrorCode.AUTH_TOKEN_INVALID);
    }
}