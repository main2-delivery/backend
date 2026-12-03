package com.main2.delivery.store.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.main2.delivery.store.service.tenant.TenantInterceptor;

import lombok.RequiredArgsConstructor;

@Configuration 
@RequiredArgsConstructor 
public class WebConfig implements WebMvcConfigurer{
    
    private final TenantInterceptor tenantInterceptor;

    @Override 
    public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(tenantInterceptor)
                .addPathPatterns("/api/owner/saas/stores/{storeId}/**");
    }
}
