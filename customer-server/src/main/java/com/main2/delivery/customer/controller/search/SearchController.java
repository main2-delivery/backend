package com.main2.delivery.customer.controller.search;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.search.SearchResponse;
import com.main2.delivery.customer.dto.search.SuggestResponse;
import com.main2.delivery.customer.service.search.SearchService;

import lombok.RequiredArgsConstructor;

// 가게·메뉴 검색 (DUDU-40). /api/customer/** 라서 고객 로그인 필요
@RestController
@RequestMapping("/api/customer/search")
@RequiredArgsConstructor
public class SearchController {
    private final SearchService searchService;

    // 검색 결과 (내 기본 주소로 배달 가능한 가게 안에서)
    @UserActivity(type = ActivityType.SEARCH, detail = "#q", condition = "#page == 0")
    @GetMapping
    public ApiResponse<SearchResponse> search(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(searchService.search(loginUser.id(), q, page, size));
    }

    // 자동완성 (내 기본 주소로 배달 가능한 가게 안에서)
    @GetMapping("/suggest")
    public ApiResponse<SuggestResponse> suggest(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam String q) {
        return ApiResponse.ok(new SuggestResponse(searchService.suggest(loginUser.id(), q)));
    }
}