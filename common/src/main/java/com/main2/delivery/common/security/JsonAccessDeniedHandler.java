package com.main2.delivery.common.security;

import java.io.IOException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.main2.delivery.common.exception.CommonErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 403: 로그인은 했는데 역할이 맞지 않을 때 (예: 고객이 업주 주소)
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final SecurityErrorResponder errorResponder;

    public  JsonAccessDeniedHandler(SecurityErrorResponder errorResponder){
        this.errorResponder = errorResponder;
    }

    @Override 
    public void handle(HttpServletRequest request, HttpServletResponse response,
                AccessDeniedException accessDeniedException ) throws IOException {
        errorResponder.write(response, CommonErrorCode.COMMON_FORBIDDEN);
    }
}
