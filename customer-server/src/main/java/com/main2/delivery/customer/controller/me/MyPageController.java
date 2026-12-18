package com.main2.delivery.customer.controller.me;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.me.NotificationSettingRequest;
import com.main2.delivery.customer.dto.me.NotificationSettingResponse;
import com.main2.delivery.customer.service.me.NotificationSettingService;

import lombok.RequiredArgsConstructor;

// 마이 -> 설정 (알림 수신 설정). 프로필 - 비밀번호도 여기에 추가 예정
@RestController
@RequestMapping("/api/customer/me")
@RequiredArgsConstructor
public class MyPageController {
    private final NotificationSettingService notificationSettingService;

    @GetMapping("/notification-settings")
    public ApiResponse<NotificationSettingResponse> notificationSettings(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(notificationSettingService.get(loginUser.id()));
    }

    @PatchMapping("/notification-settings")
    public ApiResponse<NotificationSettingResponse> updateNotificationSettings(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody NotificationSettingRequest req) {
        return ApiResponse.ok(notificationSettingService.update(loginUser.id(), req));
    }
}
