package com.main2.delivery.owner.controller.store;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.store.StoreCategoryResponseDto;
import com.main2.delivery.owner.service.store.StoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 가게 카테고리 목록 (입점 신청 때 고르는 업종). 고객 서버 GET /api/customer/categories 와 같은 테이블·순서
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/categories")
public class StoreCategoryController {

    private final StoreService storeService;

    @GetMapping
    public ApiResponse<List<StoreCategoryResponseDto>> getCategories() {
        return ApiResponse.ok(storeService.getCategories());
    }
}
