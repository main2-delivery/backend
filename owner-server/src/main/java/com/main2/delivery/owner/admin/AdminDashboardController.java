package com.main2.delivery.owner.admin;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.ActivityLogResponse;
import com.main2.delivery.owner.admin.dto.AdminRobotResponse;
import com.main2.delivery.owner.admin.dto.DashboardSummaryResponse;
import com.main2.delivery.owner.admin.dto.DispatchMethodStatResponse;

import lombok.RequiredArgsConstructor;

// 관리자 대시보드 조회 API (#53). /api/owner/admin/** 라 AdminAccessInterceptor가 관리자만 통과시킴
// AdminController(/check)와 나눈 이유: 컨트롤러 테스트가 controllers=X 로 하나씩만 띄워서, 새 컨트롤러가 기존 테스트에 영향 없음
@RestController
@RequestMapping("/api/owner/admin")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/dashboard/summary")
    public ApiResponse<DashboardSummaryResponse> summary() {
        return ApiResponse.ok(adminDashboardService.summary());
    }

    @GetMapping("/robots")
    public ApiResponse<List<AdminRobotResponse>> robots() {
        return ApiResponse.ok(adminDashboardService.robots());
    }

    @GetMapping("/dispatch/stats")
    public ApiResponse<List<DispatchMethodStatResponse>> dispatchStats(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(adminDashboardService.dispatchStats(days));
    }

    @GetMapping("/activity-logs")
    public ApiResponse<List<ActivityLogResponse>> activityLogs(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(adminDashboardService.activityLogs(userId, type, limit));
    }

    @GetMapping("/activity-logs/summary")
    public ApiResponse<Map<String, Long>> activitySummary(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(adminDashboardService.activitySummary(days));
    }
}
