package com.main2.delivery.owner.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.main2.delivery.common.security.jwt.AuthCookies;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.common.type.Role;

// 업주 서버 전용 JWT 부품. 키·수명은 application.yml (ddip.jwt)
@Configuration
public class JwtConfig {

    private final JwtTokenProvider jwtTokenProvider;

    JwtConfig(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Bean
    JwtTokenProvider jwtTokenProvider(
            @Value("${ddip.jwt.secret}") String secret,
            @Value("${ddip.jwt.access-ttl}") Duration accessTtl,
            @Value("${ddip.jwt.refresh-ttl}") Duration refreshTtl) {
        return new JwtTokenProvider(secret, Role.OWNER, accessTtl, refreshTtl);
    }

    @Bean
    AuthCookies authCookies(
            JwtTokenProvider jwtTokenProvider,
            @Value("${ddip.jwt.cookie-secure:flase}") boolean secrure) {
        return new AuthCookies(secrure, "/api/owner/auth",
                jwtTokenProvider.getAccessTtl(), jwtTokenProvider.getRefreshTtl());
    }
}
