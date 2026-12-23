package com.main2.delivery.owner.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.InsightResponse;

import lombok.RequiredArgsConstructor;

// 관리자 대시보드 인사이트 카드 (DUDU-131). /api/owner/admin/** 라 관리자만 (AdminAccessInterceptor)
@RestController
@RequestMapping("/api/owner/admin/insight")
@RequiredArgsConstructor
public class AdminInsightController {

    private final InsightService insightService;

    // 1시간 안에 만든 게 있으면 그대로 (LLM 을 매번 부르지 않게)
    @GetMapping
    public ApiResponse<InsightResponse> insight() {
        return ApiResponse.ok(insightService.get(false));
    }

    // 다시 만들기
    @PostMapping("/refresh")
    public ApiResponse<InsightResponse> refresh() {
        return ApiResponse.ok(insightService.get(true));
    }
}
