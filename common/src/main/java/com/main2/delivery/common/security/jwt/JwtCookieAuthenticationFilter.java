package com.main2.delivery.common.security.jwt;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.LoginUser;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 쿠키(access_token)에서 JWT를 꺼내 검사하고, 정상이면 LoginUser를 SecurityContext에 넣는다
// 쿠키가 없거나 토큰이 이상해도 여기서 막지 않고 그냥 통과 (막는 것은 URL 권한과 401 처리기 몫, PR C)
// 토큰이 이상하면 이유(만료/잘못됨)를 요청에 메모해 두고, 401 처리기가 그 코드로 응답한다
// @Component를 붙이지 않는다 → 붙이면 톰캣 필터로도 등록돼 두 번 실행됨. SecurityConfig에서 new로 넣음
public class JwtCookieAuthenticationFilter extends OncePerRequestFilter {

    public static final String ERROR_ATTRIBUTE = "ddip.auth.tokenError";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtCookieAuthenticationFilter(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        Cookie cookie = WebUtils.getCookie(request, AuthCookies.ACCESS_COOKIE);
        if(cookie != null && !cookie.getValue().isBlank()){
            authenticate(request, cookie.getValue());
        }
        chain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String token){
        Jwt jwt;
        try{
            jwt = jwtTokenProvider.decode(token);
        }catch(JwtValidationException e){
            // 서명은 맞는데 검사 항목(만료 등)에서 떨어짐
            request.setAttribute(ERROR_ATTRIBUTE, 
                isExpired(e) ? AuthErrorCode.AUTH_TOKEN_EXPIRED : AuthErrorCode.AUTH_TOKEN_INVALID);
            return;
        }catch (JwtException e){
            // 서명이 안 맞음(위조,다른 서버 토큰) 또는 형식이 깨짐
            request.setAttribute(ERROR_ATTRIBUTE, AuthErrorCode.AUTH_TOKEN_INVALID);           
            return ;
        }

        String type = jwt.getClaimAsString(JwtTokenProvider.TYPE_CLAIM);
        String role = jwt.getClaimAsString(JwtTokenProvider.ROLE_CLAIM);
        // 리프레시 토큰을 엑세스 자리에 넣었거나, 이 서버 역할이 아닌 토큰
        if(!JwtTokenProvider.ACCESS.equals(type) || !jwtTokenProvider.getRole().name().equals(role)){
            request.setAttribute(ERROR_ATTRIBUTE, AuthErrorCode.AUTH_TOKEN_INVALID);
            return;
        }

        LoginUser user = new LoginUser(Long.valueOf(jwt.getSubject()), jwtTokenProvider.getRole());
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
            user, null, List.of(new SimpleGrantedAuthority(user.role().authority())));
        
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    // 만료 검사기는 "Jwt expired at ..." 설명을 남김
    private boolean isExpired(JwtValidationException e){
        for (OAuth2Error error : e.getErrors()){
            String description = error.getDescription();
            if(description != null && description.contains("expired")){
                return true;
            }
        }
        return false;
    }
}
