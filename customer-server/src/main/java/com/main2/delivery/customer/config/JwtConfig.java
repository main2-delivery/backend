package com.main2.delivery.customer.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.main2.delivery.common.security.jwt.AuthCookies;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.common.type.Role;

// 고객 서버 전용 JWT 부품. 키·수명은 application.yml (ddip.jwt)
@Configuration
public class JwtConfig {

    @Bean
    JwtTokenProvider jwtTokenProvider(
            @Value("${ddip.jwt.secret}") String secret,
            @Value("${ddip.jwt.access-ttl}") Duration accessTtl, // "30m" → 30분으로 자동 변환
            @Value("${ddip.jwt.refresh-ttl}") Duration refreshTtl) {
        return new JwtTokenProvider(secret, Role.CUSTOMER, accessTtl, refreshTtl);
    }

    @Bean
    AuthCookies authCookies(
            JwtTokenProvider jwtTokenProvider,
            @Value("${ddip.jwt.cookie-secure:false}") boolean secure) {
        return new AuthCookies(secure, "/api/customer/auth",
                jwtTokenProvider.getAccessTtl(), jwtTokenProvider.getRefreshTtl());
    }

}
