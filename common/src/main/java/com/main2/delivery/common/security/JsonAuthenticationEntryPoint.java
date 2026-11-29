package com.main2.delivery.common.security;

import java.io.IOException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.common.security.jwt.JwtCookieAuthenticationFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 401: 로그인이 필요한 주소에 사용자 없이 들어왔을 때
// JWT 필터가 남긴 메모(만료/잘못된 토큰)가 있으면 그 코드로, 없으면(쿠키 없음) COMMON_UNAUTHORIZED
public class JsonAuthenticationEntryPoint
        implements AuthenticationEntryPoint {

    private final SecurityErrorResponder errorResponder;

    public JsonAuthenticationEntryPoint(SecurityErrorResponder errorResponder) {
        this.errorResponder = errorResponder;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        Object tokenError = request.getAttribute(JwtCookieAuthenticationFilter.ERROR_ATTRIBUTE);

        ErrorCode errorCode = CommonErrorCode.COMMON_UNAUTHORIZED;
        if(tokenError instanceof ErrorCode code){
            errorCode = code;
        }
        errorResponder.write(response, errorCode);
    }

}
