package com.main2.delivery.owner.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.main2.delivery.owner.admin.AdminAccessInterceptor;

import lombok.RequiredArgsConstructor;

// 관리자 화면 주소에만 접근 제한 인터셉터를 건다 (#53)
@Configuration
@RequiredArgsConstructor
public class AdminWebConfig implements WebMvcConfigurer {

    private final AdminAccessInterceptor adminAccessInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminAccessInterceptor).addPathPatterns("/api/owner/admin/**");
    }
}
