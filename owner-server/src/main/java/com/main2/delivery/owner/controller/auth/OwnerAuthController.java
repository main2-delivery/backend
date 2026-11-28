package com.main2.delivery.owner.controller.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.auth.OwnerSignupRequest;
import com.main2.delivery.owner.dto.auth.OwnerSignupResponse;
import com.main2.delivery.owner.service.auth.OwnerAuthService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 업주 회원가입·로그인 (로그인·내 정보는 다음 단계)
@RestController
@RequestMapping("/api/owner/auth")
@RequiredArgsConstructor
public class OwnerAuthController {

    private final OwnerAuthService ownerAuthService;

    // 회원가입
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OwnerSignupResponse> signUp(@Valid @RequestBody OwnerSignupRequest req) {
        return ApiResponse.ok(ownerAuthService.signUp(req));
    }
}