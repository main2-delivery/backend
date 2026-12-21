package com.main2.delivery.owner.controller.internal;

import com.main2.delivery.owner.service.menu.MenuService;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.menu.InternalMenuResponse;
import com.main2.delivery.owner.dto.store.StoreOwnerResponseDto;
import com.main2.delivery.owner.service.store.StoreOwnerQueryService;

import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/internal/stores")
@RequiredArgsConstructor 
public class InternalStoreController {
    
    private final MenuService menuService;
    private final StoreOwnerQueryService storeOwnerQueryService;

    @GetMapping("/{storeId}/owner")
    public ApiResponse<StoreOwnerResponseDto> owner(@PathVariable Long storeId){
        return ApiResponse.ok(storeOwnerQueryService.findOwner(storeId));
    }

    @GetMapping("/{storeId}/menus")
    public ApiResponse<List<InternalMenuResponse>> menus(@PathVariable Long storeId){
        return ApiResponse.ok(menuService.findMenusForSync(storeId));
    }
}
