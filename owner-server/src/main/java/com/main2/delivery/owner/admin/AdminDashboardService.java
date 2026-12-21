package com.main2.delivery.owner.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.owner.admin.dto.ActivityLogResponse;
import com.main2.delivery.owner.admin.dto.AdminRobotResponse;
import com.main2.delivery.owner.admin.dto.DashboardSummaryResponse;
import com.main2.delivery.owner.admin.dto.DispatchMethodStatResponse;

import lombok.RequiredArgsConstructor;

// 관리자 대시보드 (#53): 기간 계산 + 입력값 범위 제한만 하고 조회는 AdminStatsRepository
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");   // 주문 내역(OwnerOrderHistoryService)과 같은 기준
    private static final int MAX_DAYS = 90;     // 행동 로그를 90일치 넣어 둠 (#69 가짜 로그)
    private static final int MAX_LIMIT = 200;

    private final AdminStatsRepository adminStatsRepository;

    public DashboardSummaryResponse summary() {
        LocalDateTime today = LocalDate.now(KST).atStartOfDay();
        return DashboardSummaryResponse.builder()
                .orderCounts(adminStatsRepository.countOrdersByStatus(today))
                .sales(adminStatsRepository.sumSales(today))
                .deliveryCounts(adminStatsRepository.countDeliveriesByStatus(today))
                .avgDeliveryMinutes(adminStatsRepository.avgDeliveryMinutes(today))
                .robotCounts(adminStatsRepository.countRobotsByStatus())
                .build();
    }

    public List<AdminRobotResponse> robots() {
        return adminStatsRepository.findRobots();
    }

    public List<DispatchMethodStatResponse> dispatchStats(int days) {
        return adminStatsRepository.dispatchStats(since(days));
    }

    public List<ActivityLogResponse> activityLogs(Long userId, String type, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        return adminStatsRepository.findActivityLogs(userId, type, safeLimit);
    }

    public Map<String, Long> activitySummary(int days) {
        return adminStatsRepository.countActivitiesByType(since(days));
    }

    // days=1 → 오늘 0시부터, days=7 → 6일 전 0시부터. 1~90으로 제한 (너무 큰 값으로 전체 테이블 훑기 방지)
    private LocalDateTime since(int days) {
        int safeDays = Math.max(1, Math.min(days, MAX_DAYS));
        return LocalDate.now(KST).minusDays(safeDays - 1L).atStartOfDay();
    }
}
