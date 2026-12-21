package com.main2.delivery.owner.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.ActiveDeliveryResponse;
import com.main2.delivery.owner.admin.dto.ActivityLogPageResponse;
import com.main2.delivery.owner.admin.dto.AdminRobotResponse;
import com.main2.delivery.owner.admin.dto.DashboardSummaryResponse;
import com.main2.delivery.owner.admin.dto.DispatchMethodStatResponse;

import lombok.RequiredArgsConstructor;

// 관리자 대시보드 조회 API (#53). /api/owner/admin/** 라 AdminAccessInterceptor가 관리자만 통과시킴
// AdminController(/check)와 나눈 이유: 컨트롤러 테스트가 controllers=X 로 하나씩만 띄워서, 새 컨트롤러가 기존 테스트에 영향 없음
// 기간(from, to: 2026-12-21 형식)은 없으면 오늘 하루, 하나만 주면 그날 하루, 둘 다 주면 그 기간 (최대 90일)
@RestController
@RequestMapping("/api/owner/admin")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/dashboard/summary")
    public ApiResponse<DashboardSummaryResponse> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(adminDashboardService.summary(from, to));
    }

    // 관제 지도 경로 표시: 진행 중 배달(로봇·가게·집) + 지금 단계의 길. 화면이 5초마다 부름
    @GetMapping("/deliveries/active")
    public ApiResponse<List<ActiveDeliveryResponse>> activeDeliveries() {
        return ApiResponse.ok(adminDashboardService.activeDeliveries());
    }

    @GetMapping("/robots")
    public ApiResponse<List<AdminRobotResponse>> robots() {
        return ApiResponse.ok(adminDashboardService.robots());
    }

    @GetMapping("/dispatch/stats")
    public ApiResponse<List<DispatchMethodStatResponse>> dispatchStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(adminDashboardService.dispatchStats(from, to));
    }

    // 첫 페이지: 커서 없이 / 다음 페이지: 응답의 nextCursorTime·nextCursorId 를 cursorTime·cursorId 로 (기간·조건은 그대로)
    @GetMapping("/activity-logs")
    public ApiResponse<ActivityLogPageResponse> activityLogs(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime cursorTime,
            @RequestParam(required = false) Long cursorId,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(adminDashboardService.activityLogs(from, to, userId, type, cursorTime, cursorId, limit));
    }

    @GetMapping("/activity-logs/summary")
    public ApiResponse<Map<String, Long>> activitySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(adminDashboardService.activitySummary(from, to));
    }
}
