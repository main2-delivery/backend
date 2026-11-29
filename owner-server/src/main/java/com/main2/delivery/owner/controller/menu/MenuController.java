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

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.menu.MenuCreateResponse;
import com.main2.delivery.owner.dto.menu.MenuFlagRequest;
import com.main2.delivery.owner.dto.menu.MenuRequest;
import com.main2.delivery.owner.dto.menu.MenuResponse;
import com.main2.delivery.owner.exception.OwnerErrorCode;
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
        return ApiResponse.ok(menuService.findMenus(loginOwnerId(user), storeId));
    }

    @PostMapping("/stores/{storeId}/menus")
    public ResponseEntity<ApiResponse<MenuCreateResponse>> create(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long storeId,
        @Valid @RequestBody MenuRequest req
    ){
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(menuService.create(loginOwnerId(user), storeId, req)));
    }

    @GetMapping("/menus/{menuId}")
    public ApiResponse<MenuResponse> findMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId
    ){
        return ApiResponse.ok(menuService.findMenu(loginOwnerId(user), menuId));
    }

    @PutMapping("/menus/{menuId}")
    public ApiResponse<MenuResponse> updateMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuRequest req
    ){
        return ApiResponse.ok(menuService.updateMenu(loginOwnerId(user), menuId, req));
    }

    @DeleteMapping("/menus/{menuId}")
    public ApiResponse<Void> deleteMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId
    ){
        menuService.deleteMenu(loginOwnerId(user), menuId);
        return ApiResponse.ok();
    }

    @PatchMapping("/menus/{menuId}/sold-out")
    public ApiResponse<MenuResponse> changeSoldOut(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuFlagRequest req
    ){
        return ApiResponse.ok(menuService.changeSoldOut(loginOwnerId(user), menuId, req));
    }

    @PatchMapping("/menus/{menuId}/hidden")
    public ApiResponse<MenuResponse> changeHidden(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuFlagRequest req
    ){
        return ApiResponse.ok(menuService.changeHidden(loginOwnerId(user), menuId, req));
    }

    @PatchMapping("/menus/{menuId}/representative")
    public ApiResponse<MenuResponse> changeRepresentative(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId,
        @Valid @RequestBody MenuFlagRequest req
    ){
        return ApiResponse.ok(menuService.changeRepresentative(loginOwnerId(user), menuId, req));
    }

    @PostMapping("/menus/{menuId}/copy")
    public ResponseEntity<ApiResponse<MenuCreateResponse>> copyMenu(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long menuId
    ){
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(menuService.copyMenu(loginOwnerId(user), menuId)));
    }

    // 로그인 업주 id (가게·주문 컨트롤러와 같은 규칙, docs/auth.md)
    private Long loginOwnerId(LoginUser user) {
        if (user == null) {
            throw new BusinessException(CommonErrorCode.COMMON_UNAUTHORIZED);
        }
        if (!user.isOwner()) {
            throw new BusinessException(OwnerErrorCode.OWNER_ROLE_REQUIRED);
        }
        return user.id();
    }

}
