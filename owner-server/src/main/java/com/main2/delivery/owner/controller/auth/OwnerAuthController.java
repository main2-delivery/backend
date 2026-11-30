package com.main2.delivery.owner.controller.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.common.security.jwt.AuthCookies;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.owner.dto.auth.OwnerLoginRequest;
import com.main2.delivery.owner.dto.auth.OwnerLoginResponse;
import com.main2.delivery.owner.dto.auth.OwnerMeResponse;
import com.main2.delivery.owner.dto.auth.OwnerSignupRequest;
import com.main2.delivery.owner.dto.auth.OwnerSignupResponse;
import com.main2.delivery.owner.service.auth.OwnerAuthService;
import com.main2.delivery.owner.service.auth.OwnerLoginService;
import com.main2.delivery.owner.service.auth.OwnerTokenService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 업주 회원가입·로그인 (내 정보·재발급·로그아웃은 #32)
@RestController
@RequestMapping("/api/owner/auth")
@RequiredArgsConstructor
public class OwnerAuthController {

    private final OwnerAuthService ownerAuthService;
    private final OwnerLoginService ownerLoginService;
    private final OwnerTokenService ownerTokenService;
    private final AuthCookies authCookies;

    // 회원가입
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OwnerSignupResponse> signUp(@Valid @RequestBody OwnerSignupRequest req) {
        return ApiResponse.ok(ownerAuthService.signUp(req));
    }

    // 로그인: 토큰 두 개를 Set-Cookie 헤더로 내려줌
    @PostMapping("/login")
    public ApiResponse<OwnerLoginResponse> login(
            @Valid @RequestBody OwnerLoginRequest req,
            HttpServletResponse response) {
        IssuedTokens tokens = ownerLoginService.login(req);

        addTokenCookies(response, tokens);

        return ApiResponse.ok(new OwnerLoginResponse(tokens.getId()));
    }

    // 재발급: 리프레시 쿠키(이 경로로만 전송됨) -> 새 토큰 두 개로 교체
    @PostMapping("/refresh")
    public ApiResponse<OwnerLoginResponse> refresh(
        @CookieValue(name = AuthCookies.REFRESH_COOKIE, required = false) String refreshToken,
        HttpServletResponse response ){
            IssuedTokens tokens = ownerTokenService.refresh(refreshToken);
            
            addTokenCookies(response, tokens);

            return ApiResponse.ok(new OwnerLoginResponse(tokens.getId()));
    }

    // 로그아웃: 리프레시 번호 폐기 + 쿠키 두 개 삭제 (토큰이 이상해도 항상 200)
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
        @CookieValue(name = AuthCookies.REFRESH_COOKIE, required = false) String rereshToken,
        HttpServletResponse response ){
            ownerTokenService.logout(rereshToken);

            response.addHeader(HttpHeaders.SET_COOKIE, authCookies.expireAccess().toString());
            response.addHeader(HttpHeaders.SET_COOKIE, authCookies.expireRefresh().toString());

            return ApiResponse.ok();
    }

    // 내 정보: 쿠키 로그인으로 들어온 업주
    @GetMapping("/me")
    public ApiResponse<OwnerMeResponse> me(@AuthenticationPrincipal LoginUser user){
        return ApiResponse.ok(ownerAuthService.me(user.id()));
    }
    

    private void addTokenCookies(HttpServletResponse response, IssuedTokens tokens){
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.access(tokens.getAccessToken()).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.refresh(tokens.getRefreshToken()).toString());
    }
}