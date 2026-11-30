package com.main2.delivery.common.security;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.main2.delivery.common.security.jwt.JwtCookieAuthenticationFilter;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;

import jakarta.servlet.DispatcherType;
import tools.jackson.databind.json.JsonMapper;

// 서버 4개 공통 보안 설정
// 필터 순서: JWT 쿠키 필터 -> 개발용 헤더 필터(켜져 있을 때) -> URL 권한
// URL 권한: 공개 주소 외 /api/customer/** 는 CUSTOMER, /api/owner/** 는 OWNER
// 실패 응답: 401(JsonAuthenticationEntryPoint), 403(JsonAccessDeniedHandler) 모두 ApiResponse

@Configuration
public class SecurityConfig {

    // 로그인 없이 부르는 인증 주소 (내 정보 /me 는 로그인 필요)
    private static final String[] AUTH_PUBLIC = {
            "/api/customer/auth/signup", "/api/customer/auth/login",
            "/api/customer/auth/refresh", "/api/customer/auth/logout",
            "/api/owner/auth/signup", "/api/owner/auth/login",
            "/api/owner/auth/refresh", "/api/owner/auth/logout"
    };

    // 로그인 없이 둘러볼 수 있는 고객 화면 (GET만): 가게 목록,상세,메뉴판,가게 리뷰,카테고리
    private static final String[] CUSTOMER_BROWSE = {
            "/api/customer/stores/**", "/api/customer/categories/**"
    };

    @Bean
    SecurityErrorResponder securityErrorResponder(JsonMapper jsonMapper) {
        return new SecurityErrorResponder(jsonMapper);
    }

    // 쿠키를 실은 요청을 브라우저가 보내려면 CORS에서 credentials 허용이 필요
    // (allowCredentials(true)일 때는 Origin에 * 를 쓸 수 없어 패턴으로 지정)
    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${ddip.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}") List<String> allowedOriginPatterns) {

        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(allowedOriginPatterns);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config); // /internal/** 은 서버끼리만이라 열지 않음
        return source;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityErrorResponder errorResponder,
            CorsConfigurationSource corsConfigurationSource,
            ObjectProvider<JwtTokenProvider> jwtTokenProviders,
            @Value("${ddip.auth.dev-header.enabled:false}") boolean devHeaderEnabled)
            throws Exception {
        http.csrf(csrf -> csrf.disable()) // 쿠키 SameSite로 대응
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .formLogin(form -> form.disable()) // 로그인 화면 안 씀 (API 서버)
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable()) // 로그아웃은 우리 API로 (# 32)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(new JsonAuthenticationEntryPoint(errorResponder))
                        .accessDeniedHandler(new JsonAccessDeniedHandler(errorResponder)))
                .authorizeHttpRequests(auth -> auth
                        // SSE,비동기 응답의 두 번째 처리, 에러 페이지 이동은 다시 막지 않ㅇ므
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll() // CORS 사전 요청
                        .requestMatchers(AUTH_PUBLIC).permitAll()
                        .requestMatchers(HttpMethod.GET, CUSTOMER_BROWSE).permitAll()
                        .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/owner/**").hasRole("OWNER")
                        .requestMatchers("/api/**").authenticated() // 앞으로 생길 다른 서버 API
                        .anyRequest().permitAll()); // /actuator 등 API 밖 주소

        // JWT 발급 부품이 있는 서버(고객,업주)에만 쿠키 필터를 끼움, 없는 서버(배달 등)는 null
        JwtTokenProvider jwtTokenProvider = jwtTokenProviders.getIfAvailable();

        if (jwtTokenProvider != null) {
            http.addFilterBefore(
                    new JwtCookieAuthenticationFilter(jwtTokenProvider),
                    UsernamePasswordAuthenticationFilter.class);
        }

        if (devHeaderEnabled) {
            DevHeaderAuthenticationFilter devHeaderFilter = new DevHeaderAuthenticationFilter(errorResponder);
            if (jwtTokenProvider != null) {
                // 쿠키 필터 바로 뒤: 쿠키 로그인이 있으면 헤더 필터는 건너뜀
                http.addFilterAfter(devHeaderFilter, JwtCookieAuthenticationFilter.class);
            } else {
                http.addFilterBefore(devHeaderFilter, UsernamePasswordAuthenticationFilter.class);
            }
        }
        return http.build();
    }
}
