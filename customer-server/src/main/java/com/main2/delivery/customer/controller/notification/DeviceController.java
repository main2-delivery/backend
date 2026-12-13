package com.main2.delivery.customer.controller.notification;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.service.notification.DeviceService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    // [1] 기기 토큰 등록
    @PutMapping("/{fcmToken}")
    public ApiResponse<Void> register(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String fcmToken) {
        deviceService.register(loginUser.id(), fcmToken);
        return ApiResponse.ok();
    }

    // [2] 기기 토큰 해제
    @DeleteMapping("/{fcmToken}")
    public ApiResponse<Void> unregister(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String fcmToken) {
        deviceService.unregister(loginUser.id(), fcmToken);
        return ApiResponse.ok();
    }
}