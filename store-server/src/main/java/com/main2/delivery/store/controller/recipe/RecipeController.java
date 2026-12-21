package com.main2.delivery.store.controller.recipe;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.recipe.RecipeResponse;
import com.main2.delivery.store.dto.recipe.RecipeUpdateRequest;
import com.main2.delivery.store.service.recipe.RecipeService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// [목적] 메뉴 레시피 (매장·주인 확인은 TenantInterceptor 가 먼저 함)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/menus/{menuId}/recipe")
public class RecipeController {
    private final RecipeService recipeService;

    @GetMapping
    public ApiResponse<RecipeResponse> get(@PathVariable Long menuId){
        return ApiResponse.ok(recipeService.getRecipe(menuId));
    }

    // 통째로 저장 (보낸 목록이 이 메뉴의 새 레시피)
    @PutMapping
    public ApiResponse<RecipeResponse> replace(@PathVariable Long menuId,
                                               @Valid @RequestBody RecipeUpdateRequest request){
        return ApiResponse.ok(recipeService.replace(menuId, request));
    }
}