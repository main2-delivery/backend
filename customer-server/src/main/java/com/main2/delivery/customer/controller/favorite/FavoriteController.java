package com.main2.delivery.customer.controller.favorite;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.favorite.FavoriteStoreResponse;
import com.main2.delivery.customer.service.favorite.FavoriteService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/favorites")
@RequiredArgsConstructor
public class FavoriteController {
    private final FavoriteService favoriteService;

    // [1] 내 찜 목록
    @GetMapping
    public ApiResponse<List<FavoriteStoreResponse>> getFavorites(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(favoriteService.getFavorites(loginUser.id()));
    }

    // [2] 찜하기 (PUT: "찜 상태로 만든다" → 여러 번 보내도 결과가 같음)
    @UserActivity(type = ActivityType.FAVORITE_ADD, targetId = "#storeId")
    @PutMapping("/{storeId}")
    public ApiResponse<Void> addFavorite(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long storeId) {
        favoriteService.addFavorite(loginUser.id(), storeId);
        return ApiResponse.ok();
    }

    // [3] 찜 해제
    @UserActivity(type = ActivityType.FAVORITE_REMOVE, targetId = "#storeId")
    @DeleteMapping("/{storeId}")
    public ApiResponse<Void> removeFavorite(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long storeId) {
        favoriteService.removeFavorite(loginUser.id(), storeId);
        return ApiResponse.ok();
    }
}