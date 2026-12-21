package com.main2.delivery.store.controller.menu;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.menu.MenuResponse;
import com.main2.delivery.store.service.menu.MenuSyncService;

import lombok.RequiredArgsConstructor;

// [목적] 이 매장의 메뉴 복사본 (매장·주인 확인은 TenantInterceptor 가 먼저 함)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/menus")
public class MenuController {
    private final MenuSyncService menuSyncService;

    @GetMapping
    public ApiResponse<List<MenuResponse>> list(){
        return ApiResponse.ok(menuSyncService.getMenus());
    }

    // 다시 불러오기 (업주 서버 메뉴와 똑같이 맞춤)
    @PostMapping("/sync")
    public ApiResponse<List<MenuResponse>> sync(){
        return ApiResponse.ok(menuSyncService.resync());
    }
}