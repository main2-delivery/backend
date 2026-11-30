package com.main2.delivery.common.security.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.SecurityConfig;
import com.main2.delivery.common.type.Role;

import jakarta.servlet.http.Cookie;

// TDD: 구현보다 먼저 작성한 URL 권한·401/403·CORS 규칙 (#32 PR C)
// 고객 서버라고 가정하고 고객용 JwtTokenProvider를 빈으로 넣음 (개발용 헤더는 끔)
// 만료 토큰을 만들 과거 시계 생성자를 쓰려고 jwt 패키지에 둠
@WebMvcTest(controllers = SecurityRulesTest.TestController.class, properties = "ddip.auth.dev-header.enabled=false")
@Import({ SecurityRulesTest.TestController.class, SecurityRulesTest.TestJwtConfig.class, SecurityConfig.class })
class SecurityRulesTest {

    private static final String SECRET = "customer-test-secret-0123456789-abcdef";
    private static final JwtTokenProvider CUSTOMER = new JwtTokenProvider(SECRET, Role.CUSTOMER,
            Duration.ofMinutes(30), Duration.ofDays(14));

    @Autowired
    MockMvc mockMvc;

    private Cookie accessCookie(String token) {
        return new Cookie(AuthCookies.ACCESS_COOKIE, token);
    }

    @Test
    @DisplayName("공개 주소(가게 목록)는 쿠키 없이 200")
    void publicGet_noCookie_ok() throws Exception {
        mockMvc.perform(get("/api/customer/stores"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("로그인 주소는 쿠키 없이 200")
    void login_noCookie_ok() throws Exception {
        mockMvc.perform(post("/api/customer/auth/login"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("보호 주소를 쿠키 없이 부르면 401 COMMON_UNAUTHORIZED")
    void protected_noCookie_401() throws Exception {
        mockMvc.perform(get("/api/customer/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("보호 주소를 정상 고객 쿠키로 부르면 200")
    void protected_validCookie_ok() throws Exception {
        mockMvc.perform(get("/api/customer/orders").cookie(accessCookie(CUSTOMER.createAccessToken(5L))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("만료된 쿠키면 401 AUTH_TOKEN_EXPIRED (프론트는 재발급)")
    void protected_expiredCookie_401Expired() throws Exception {
        Clock oneHourAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        JwtTokenProvider past = new JwtTokenProvider(SECRET, Role.CUSTOMER,
                Duration.ofMinutes(30), Duration.ofDays(14), oneHourAgo);

        mockMvc.perform(get("/api/customer/orders").cookie(accessCookie(past.createAccessToken(5L))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTH_TOKEN_EXPIRED"));
    }

    @Test
    @DisplayName("위조된 쿠키면 401 AUTH_TOKEN_INVALID")
    void protected_tamperedCookie_401Invalid() throws Exception {
        String token = CUSTOMER.createAccessToken(5L);

        mockMvc.perform(get("/api/customer/orders")
                .cookie(accessCookie(token.substring(0, token.length() - 2) + "xx")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTH_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("고객 쿠키로 업주 주소를 부르면 403 COMMON_FORBIDDEN")
    void ownerApi_customerCookie_403() throws Exception {
        mockMvc.perform(get("/api/owner/menus").cookie(accessCookie(CUSTOMER.createAccessToken(5L))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("COMMON_FORBIDDEN"));
    }

    @Test
    @DisplayName("CORS 사전 요청(OPTIONS)은 쿠키 없이 통과하고, 쿠키 전송을 허락한다")
    void corsPreflight_allowsCredentials() throws Exception {
        mockMvc.perform(options("/api/customer/orders")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    // 고객 서버의 JwtConfig 역할
    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        JwtTokenProvider jwtTokenProvider() {
            return CUSTOMER;
        }
    }

    // 규칙 확인용 가짜 주소들 (실제 컨트롤러 대신)
    @RestController
    static class TestController {
        @GetMapping("/api/customer/stores")
        ApiResponse<String> stores() {
            return ApiResponse.ok("stores");
        }

        @PostMapping("/api/customer/auth/login")
        ApiResponse<String> login() {
            return ApiResponse.ok("login");
        }

        @GetMapping("/api/customer/orders")
        ApiResponse<String> orders() {
            return ApiResponse.ok("orders");
        }

        @GetMapping("/api/owner/menus")
        ApiResponse<String> ownerMenus() {
            return ApiResponse.ok("menus");
        }
    }
}