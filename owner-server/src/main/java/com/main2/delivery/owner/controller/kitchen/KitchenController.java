package com.main2.delivery.owner.controller.kitchen;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.kitchen.KitchenModeRequestDto;
import com.main2.delivery.owner.dto.kitchen.KitchenStatusResponseDto;
import com.main2.delivery.owner.service.kitchen.KitchenModeService;

import lombok.RequiredArgsConstructor;

// 가게 주방 모드 — 기본 / 자동 접수 / 바쁨 (DUDU-119)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/stores/{storeId}/kitchen")
public class KitchenController {

    private final KitchenModeService kitchenModeService;

    // 1. 주방 상태 (지금 모드)
    @GetMapping
    public ApiResponse<KitchenStatusResponseDto> getKitchen(@AuthenticationPrincipal LoginUser user, @PathVariable Long storeId) {
        return ApiResponse.ok(kitchenModeService.getKitchen(user.id(), storeId));
    }

    // 2. 모드 바꾸기. 접수 대기 주문도 새 모드로 다시 예측하고 자동 접수·거절 대상이면 예약
    @AuditLog(action = "KITCHEN_MODE", targetType = "STORE", targetId = "#storeId", detail = "#request")
    @PatchMapping("/mode")
    public ApiResponse<KitchenStatusResponseDto> changeMode(@AuthenticationPrincipal LoginUser user,
            @PathVariable Long storeId, @RequestBody KitchenModeRequestDto request) {
        return ApiResponse.ok(kitchenModeService.changeMode(user.id(), storeId, request == null ? null : request.getMode()));
    }
}
