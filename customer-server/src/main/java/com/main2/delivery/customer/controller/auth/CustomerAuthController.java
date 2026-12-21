package com.main2.delivery.customer.controller.auth;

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

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.jwt.AuthCookies;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.auth.CustomerLoginRequest;
import com.main2.delivery.customer.dto.auth.CustomerLoginResponse;
import com.main2.delivery.customer.dto.auth.CustomerMeResponse;
import com.main2.delivery.customer.dto.auth.CustomerSignupRequest;
import com.main2.delivery.customer.dto.auth.CustomerSignupResponse;
import com.main2.delivery.customer.service.auth.CustomerAuthService;
import com.main2.delivery.customer.service.auth.CustomerLoginService;
import com.main2.delivery.customer.service.auth.CustomerTokenService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 고객 회원가입·로그인·재발급·로그아웃·내 정보
@RestController
@RequestMapping("/api/customer/auth")
@RequiredArgsConstructor
public class CustomerAuthController {

    private final CustomerAuthService customerAuthService;
    private final CustomerLoginService customerLoginService;
    private final CustomerTokenService customerTokenService;
    private final AuthCookies authCookies;

    // 회원가입
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerSignupResponse> signUp(@Valid @RequestBody CustomerSignupRequest req){
        return ApiResponse.ok(customerAuthService.signUp(req));
    }

    // 로그인: 토큰 두 개를 Set-Cookie 헤더로 내려줌
    @PostMapping("/login")
    public ApiResponse<CustomerLoginResponse> login(
        @Valid @RequestBody CustomerLoginRequest req, HttpServletResponse response ){
            IssuedTokens tokens = customerLoginService.login(req);

            addTokenCookies(response, tokens);

            return ApiResponse.ok(new CustomerLoginResponse(tokens.getId()));
    }

    // 재발급: 리프레시 쿠키(이 경로로만 전송됨) -> 새 토큰 두 개로 교체
    @PostMapping("/refresh")
    public ApiResponse<CustomerLoginResponse> refresh(
        @CookieValue(name = AuthCookies.REFRESH_COOKIE, required = false) String refreshToken,
        HttpServletResponse response ){
            IssuedTokens tokens = customerTokenService.refresh(refreshToken);
            
            addTokenCookies(response, tokens);

            return ApiResponse.ok(new CustomerLoginResponse(tokens.getId()));
    }

    // 로그아웃: 리프레시 번호 폐기 + 쿠키 두 개 삭제 (토큰이 이상해도 항상 200)
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
        @CookieValue(name = AuthCookies.REFRESH_COOKIE, required = false) String refreshToken,
        HttpServletResponse response ){
            customerTokenService.logout(refreshToken);

            response.addHeader(HttpHeaders.SET_COOKIE, authCookies.expireAccess().toString());
            response.addHeader(HttpHeaders.SET_COOKIE, authCookies.expireRefresh().toString());

            return ApiResponse.ok();
    }

    // 내 정보: 쿠키 로그인으로 들어온 사용자
    @UserActivity(type = ActivityType.APP_OPEN)
    @GetMapping("/me")
    public ApiResponse<CustomerMeResponse> me(@AuthenticationPrincipal LoginUser user){
        return ApiResponse.ok(customerAuthService.me(user.id()));
    }

    private void addTokenCookies(HttpServletResponse response, IssuedTokens tokens){
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.access(tokens.getAccessToken()).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.refresh(tokens.getRefreshToken()).toString());
    }
}