package com.main2.delivery.owner.controller.menu;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.menu.MenuCreateResponse;
import com.main2.delivery.owner.dto.menu.MenuFlagRequest;
import com.main2.delivery.owner.dto.menu.MenuRequest;
import com.main2.delivery.owner.dto.menu.MenuResponse;
import com.main2.delivery.owner.service.menu.MenuService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/owner")
@RequiredArgsConstructor 
public class MenuController {
    
    private final MenuService menuService;

    @GetMapping("/stores/{storeId}/menus")
    public ApiResponse<List<MenuResponse>> findMenus(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long storeId
    ){
        return ApiResponse.ok(menuService.findMenus(user.id(), storeId));
    }

    @PostMapping("/stores/{storeId}/menus")
    public ResponseEntity<ApiResponse<MenuCreateResponse>> create(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long storeId,
        @Valid @RequestBody MenuRequest req
    ){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(menuService.create(user.id(), storeId, req)));
    }

    @GetMapping("/menus/{menuId}")
    public ApiResponse<MenuResponse> findMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId
    ){
        return ApiResponse.ok(menuService.findMenu(user.id(), menuId));
    }

    @AuditLog(action = "MENU_UPDATE", targetType = "MENU", targetId = "#menuId", detail = "#req")
    @PutMapping("/menus/{menuId}")
    public ApiResponse<MenuResponse> updateMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuRequest req
    ){
        return ApiResponse.ok(menuService.updateMenu(user.id(), menuId, req));
    }

    @DeleteMapping("/menus/{menuId}")
    public ApiResponse<Void> deleteMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId
    ){
        menuService.deleteMenu(user.id(), menuId);
        return ApiResponse.ok();
    }

    @AuditLog(action = "MENU_SOLD_OUT_CHANGE", targetType = "MENU", targetId = "#menuId", detail = "#req")
    @PatchMapping("/menus/{menuId}/sold-out")
    public ApiResponse<MenuResponse> changeSoldOut(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuFlagRequest req
    ){
        return ApiResponse.ok(menuService.changeSoldOut(user.id(), menuId, req));
    }

    @PatchMapping("/menus/{menuId}/hidden")
    public ApiResponse<MenuResponse> changeHidden(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuFlagRequest req
    ){
        return ApiResponse.ok(menuService.changeHidden(user.id(), menuId, req));
    }

    @PatchMapping("/menus/{menuId}/representative")
    public ApiResponse<MenuResponse> changeRepresentative(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuFlagRequest req
    ){
        return ApiResponse.ok(menuService.changeRepresentative(user.id(), menuId, req));
    }

    // @PostMapping("/menus/{menuId}/copy")
    // public ResponseEntity<ApiResponse<MenuCreateResponse>> copyMenu(
    //     @AuthenticationPrincipal LoginUser user,
    //     @PathVariable Long menuId
    // ){
    //     return ResponseEntity.status(HttpStatus.CREATED)
    //             .body(ApiResponse.ok(menuService.copyMenu(user.id(), menuId)));
    // }

}
