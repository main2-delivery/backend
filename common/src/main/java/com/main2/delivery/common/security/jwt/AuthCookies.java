package com.main2.delivery.common.security.jwt;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

// 로그인 토큰을 담는 쿠키 만들기 (고객·업주 공통)
// HttpOnly: 자바스크립트로 못 읽음 (XSS로 토큰을 훔쳐 가지 못하게)
// SameSite=Strict: 다른 사이트에서 보낸 요청에는 쿠키가 안 붙음 (CSRF 방지)
// Secure: HTTPS에서만 보냄 (로컬은 http라 false, 배포는 true)
public class AuthCookies {

    public static final String ACCESS_COOKIE = "access_token";
    public static final String REFRESH_COOKIE = "refresh_token";

    private final boolean secure;
    private final String refreshPath;        // 리프레시 쿠키는 이 주소 아래 요청에만 붙음
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public AuthCookies(boolean secure, String refreshPath, Duration accessTtl, Duration refreshTtl){
        this.secure = secure;
        this.refreshPath = refreshPath;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    // 액세스 쿠키: 모든 API 요청에 붙음
    public ResponseCookie access(String token){
        return build(ACCESS_COOKIE, token, "/", accessTtl);
    }

    // 리프레시 쿠키: 재발급, 로그아웃 주소에만 붙음 (평소 요청엔 안 따라다님)
    public ResponseCookie refresh(String token){
        return build(REFRESH_COOKIE, token, refreshPath, refreshTtl);
    }

    // 로그아웃: 같은 이름,경로로 수명 0인 빈 쿠키를 보내면 브라우저가 지움
    public ResponseCookie expireAccess(){
        return build(ACCESS_COOKIE, "", "/", Duration.ZERO);
    }

    public ResponseCookie expireRefresh(){
        return build(REFRESH_COOKIE, "", refreshPath, Duration.ZERO);
    }

    private ResponseCookie build(String name, String value, String path, Duration maxAge){
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build();
    }
}
