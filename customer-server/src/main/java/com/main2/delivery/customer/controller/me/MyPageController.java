package com.main2.delivery.customer.controller.me;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.common.security.jwt.AuthCookies;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.customer.dto.auth.CustomerMeResponse;
import com.main2.delivery.customer.dto.me.NotificationSettingRequest;
import com.main2.delivery.customer.dto.me.NotificationSettingResponse;
import com.main2.delivery.customer.dto.me.PasswordChangeRequest;
import com.main2.delivery.customer.dto.me.ProfileUpdateRequest;
import com.main2.delivery.customer.service.me.MyProfileService;
import com.main2.delivery.customer.service.me.NotificationSettingService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 마이 -> 설정 (알림 수신 설정). 프로필 - 비밀번호도 여기에 추가 예정
@RestController
@RequestMapping("/api/customer/me")
@RequiredArgsConstructor
public class MyPageController {
    private final NotificationSettingService notificationSettingService;
    private final MyProfileService myProfileService;
    private final AuthCookies authCookies;

    @GetMapping("/notification-settings")
    public ApiResponse<NotificationSettingResponse> notificationSettings(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(notificationSettingService.get(loginUser.id()));
    }

    @UserActivity(type = ActivityType.NOTIFICATION_SETTING_CHANGE, detail = "#req")
    @PatchMapping("/notification-settings")
    public ApiResponse<NotificationSettingResponse> updateNotificationSettings(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody NotificationSettingRequest req) {
        return ApiResponse.ok(notificationSettingService.update(loginUser.id(), req));
    }

    // 프로필 꾸미기 (닉네임·이모지). 응답은 /auth/me 와 같은 모양. 닉네임 중복이면 409
    @PatchMapping("/profile")
    public ApiResponse<CustomerMeResponse> updateProfile(
            @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody ProfileUpdateRequest req) {
        return ApiResponse.ok(myProfileService.updateProfile(loginUser.id(), req));
    }

    // 비밀번호 변경 → 다른 기기 로그아웃, 이 기기는 새 토큰을 쿠키로 다시 받음
    @PatchMapping("/password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody PasswordChangeRequest req,
            HttpServletResponse response) {
        IssuedTokens tokens = myProfileService.changePassword(loginUser.id(), req);
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.access(tokens.getAccessToken()).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, authCookies.refresh(tokens.getRefreshToken()).toString());
        return ApiResponse.ok();
    }
}
