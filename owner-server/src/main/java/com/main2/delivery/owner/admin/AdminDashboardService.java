package com.main2.delivery.owner.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.event.DeliveryRoute;
import com.main2.delivery.owner.admin.dto.ActiveDeliveryResponse;
import com.main2.delivery.owner.admin.dto.ActivityLogPageResponse;
import com.main2.delivery.owner.admin.dto.ActivityLogResponse;
import com.main2.delivery.owner.admin.dto.AdminRobotResponse;
import com.main2.delivery.owner.admin.dto.DashboardSummaryResponse;
import com.main2.delivery.owner.admin.dto.DispatchMethodStatResponse;

import lombok.RequiredArgsConstructor;

// 관리자 대시보드 (#53): 기간 계산 + 입력값 검사만 하고 조회는 AdminStatsRepository
// 기간 규칙 (업주 주문 내역의 from/to 와 같은 방식)
//   둘 다 없음 → 오늘 하루 / 하나만 → 그날 하루 / 둘 다 → 그 기간 (최대 90일)
//   to 가 from 보다 앞이거나 90일 넘으면 400
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");   // 주문 내역(OwnerOrderHistoryService)과 같은 기준
    private static final int MAX_PERIOD_DAYS = 90;   // 행동 로그를 90일치 넣어 둠 (#69 가짜 로그). 너무 긴 기간으로 전체 훑기 방지
    private static final int MAX_LIMIT = 200;

    private final AdminStatsRepository adminStatsRepository;
    private final DeliveryRouteReader deliveryRouteReader;

    public DashboardSummaryResponse summary(LocalDate from, LocalDate to) {
        DateRange range = range(from, to);
        AdminStatsRepository.CommissionTotal commission = adminStatsRepository.sumCommission(range.start(), range.end());
        return DashboardSummaryResponse.builder()
                .from(range.from())
                .to(range.to())
                .orderCounts(adminStatsRepository.countOrdersByStatus(range.start(), range.end()))
                .sales(adminStatsRepository.sumSales(range.start(), range.end()))
                .commissionRevenue(commission.fee())
                .settledCount(commission.count())
                .deliveryCounts(adminStatsRepository.countDeliveriesByStatus(range.start(), range.end()))
                .avgDeliveryMinutes(adminStatsRepository.avgDeliveryMinutes(range.start(), range.end()))
                .robotCounts(adminStatsRepository.countRobotsByStatus())
                .build();
    }

    // 진행 중 배달 + 지금 단계의 길 (관제 지도에 로봇별 가게·집·선)
    public List<ActiveDeliveryResponse> activeDeliveries() {
        List<AdminStatsRepository.ActiveDeliveryRow> rows = adminStatsRepository.findActiveDeliveries();
        List<Long> ids = rows.stream()
                .map(row -> row.deliveryId())
                .toList();
        Map<Long, DeliveryRoute> routes = deliveryRouteReader.findAll(ids);
        return rows.stream()
                .map(row -> ActiveDeliveryResponse.from(row, routes.get(row.deliveryId())))
                .toList();
    }

    public List<AdminRobotResponse> robots() {
        return adminStatsRepository.findRobots();
    }

    public List<DispatchMethodStatResponse> dispatchStats(LocalDate from, LocalDate to) {
        DateRange range = range(from, to);
        return adminStatsRepository.dispatchStats(range.start(), range.end());
    }

    // limit+1개를 가져와서 넘치면 다음 페이지가 있는 것 (COUNT 쿼리 안 돌림)
    // 커서는 시각·id 둘 다 오거나 둘 다 없어야 함 (하나만 오면 400)
    public ActivityLogPageResponse activityLogs(LocalDate from, LocalDate to, Long userId, String type,
            LocalDateTime cursorTime, Long cursorId, int limit) {
        DateRange range = range(from, to);
        if ((cursorTime == null) != (cursorId == null)) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT);
        }
        int safeLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        List<ActivityLogResponse> rows = adminStatsRepository.findActivityLogs(
                range.start(), range.end(), userId, type, cursorTime, cursorId, safeLimit + 1);

        boolean hasNext = rows.size() > safeLimit;
        List<ActivityLogResponse> logs = hasNext ? rows.subList(0, safeLimit) : rows;
        ActivityLogResponse last = hasNext ? logs.get(logs.size() - 1) : null;
        return ActivityLogPageResponse.builder()
                .logs(logs)
                .nextCursorTime(last == null ? null : last.getOccurredAt())
                .nextCursorId(last == null ? null : last.getLogId())
                .hasNext(hasNext)
                .build();
    }

    public Map<String, Long> activitySummary(LocalDate from, LocalDate to) {
        DateRange range = range(from, to);
        return adminStatsRepository.countActivitiesByType(range.start(), range.end());
    }

    private DateRange range(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(KST);
        LocalDate first = from != null ? from : (to != null ? to : today);
        LocalDate last = to != null ? to : first;
        if (last.isBefore(first) || ChronoUnit.DAYS.between(first, last) + 1 > MAX_PERIOD_DAYS) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT);
        }
        // 조회는 [첫날 0시, 마지막날 다음날 0시) → 마지막 날 23:59:59.999 까지 빠짐없이
        return new DateRange(first, last, first.atStartOfDay(), last.plusDays(1).atStartOfDay());
    }

    // 화면에 돌려줄 날짜(from, to) + 쿼리에 쓸 시각(start 이상 end 미만)
    private record DateRange(LocalDate from, LocalDate to, LocalDateTime start, LocalDateTime end) {
    }
}
