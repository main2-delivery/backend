package com.main2.delivery.store.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.common.type.Role;

@Configuration 
public class JwtConfig {
    
    @Bean 
    JwtTokenProvider jwtTokenProvider(
        @Value("${ddip.jwt.secret}") String secret,
        @Value("${ddip.jwt.access-ttl}") Duration accessTtl,
        @Value("${ddip.jwt.refresh-ttl}") Duration refreshTtl){
            return new JwtTokenProvider(secret, Role.OWNER, accessTtl, refreshTtl);
        }
}
