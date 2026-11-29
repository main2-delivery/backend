package com.main2.delivery.owner.controller.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.jwt.AuthCookies;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.owner.dto.auth.OwnerLoginRequest;
import com.main2.delivery.owner.dto.auth.OwnerLoginResponse;
import com.main2.delivery.owner.dto.auth.OwnerSignupRequest;
import com.main2.delivery.owner.dto.auth.OwnerSignupResponse;
import com.main2.delivery.owner.service.auth.OwnerAuthService;
import com.main2.delivery.owner.service.auth.OwnerLoginService;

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

        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.access(tokens.getAccessToken()).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.refresh(tokens.getRefreshToken()).toString());

        return ApiResponse.ok(new OwnerLoginResponse(tokens.getId()));
    }
}