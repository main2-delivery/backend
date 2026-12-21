package com.main2.delivery.customer.controller.store;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.store.MenuResponse;
import com.main2.delivery.customer.dto.store.StoreDetailResponse;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.service.store.StoreService;
import com.main2.delivery.customer.service.store.StoreSort;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/stores")
@RequiredArgsConstructor
public class StoreController {
    private final StoreService storeService;

    // [1] 배달 가능 가게 목록
    // sort: DEFAULT(추천순) / DISTANCE / RATING / DELIVERY_FEE. 없거나 모르는 값이면 추천순 (DUDU-38)
    @UserActivity(type = ActivityType.STORE_LIST_VIEW, targetId = "#categoryId", detail = "#sort", condition = "#page == 0")
    @GetMapping
    public ApiResponse<List<StoreListResponse>> findStores(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // GET /stores/** 는 로그인 없이도 들어올 수 있는 공개 주소라서 loginUser 가 null 일 수 있다
        // 이 목록은 "내 기본 주소" 기준이라 로그인이 꼭 필요하므로 없으면 401 로 돌려보낸다
        if (loginUser == null) {
            throw new BusinessException(CommonErrorCode.COMMON_UNAUTHORIZED);
        }
        return ApiResponse.ok(storeService.findStores(loginUser.id(), categoryId, StoreSort.from(sort), page, size));
    }

    // [2] 가게 상세 (로그인 없이 가능)
    @UserActivity(type = ActivityType.STORE_VIEW, targetId = "#storeId")
    @GetMapping("/{storeId}")
    public ApiResponse<StoreDetailResponse> findStoreDetail(@PathVariable Long storeId) {
        return ApiResponse.ok(storeService.findStoreDetail(storeId));
    }

    // [3] 메뉴판 (로그인 없이 가능)
    @GetMapping("/{storeId}/menus")
    public ApiResponse<List<MenuResponse>> findMenus(@PathVariable Long storeId) {
        return ApiResponse.ok(storeService.findMenus(storeId));
    }
}