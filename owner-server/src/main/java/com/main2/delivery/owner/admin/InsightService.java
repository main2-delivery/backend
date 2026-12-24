package com.main2.delivery.owner.admin;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.main2.delivery.owner.admin.dto.InsightResponse;
import com.main2.delivery.owner.client.InsightMlClient;

// 운영 인사이트 카드 (DUDU-131): 오늘(어제와 비교) 숫자를 모아 ml-python 에 넘기면 LLM 이 할 일 3가지로
// LLM 에는 숫자·이름표만 보냄 (고객 이름·연락처·주문 내용 같은 개인정보는 안 보냄)
// 결과는 1시간 메모리 캐시: 대시보드를 열 때마다 LLM 을 부르지 않게. "다시 만들기"로 새로
@Service
public class InsightService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final AdminStatsRepository adminStatsRepository;
    private final ChurnService churnService;
    private final InsightMlClient insightMlClient;
    private final Duration cacheTtl;

    private volatile Cached cached;

    public InsightService(AdminStatsRepository adminStatsRepository, ChurnService churnService,
            InsightMlClient insightMlClient,
            @Value("${ddip.insight.cache-minutes:60}") long cacheMinutes) {
        this.adminStatsRepository = adminStatsRepository;
        this.churnService = churnService;
        this.insightMlClient = insightMlClient;
        this.cacheTtl = Duration.ofMinutes(cacheMinutes);
    }

    public InsightResponse get(boolean refresh) {
        Cached current = cached;
        LocalDateTime now = LocalDateTime.now(KST);
        if (!refresh && current != null && current.createdAt().plus(cacheTtl).isAfter(now)) {
            return current.response();
        }
        LocalDate today = now.toLocalDate();
        String period = today + " (어제와 비교)";
        Notes notes = new Notes();
        List<Map<String, Object>> metrics = metrics(today, notes);
        InsightResponse response = InsightResponse.from(insightMlClient.daily(period, metrics, notes.lines), period, now);
        cached = new Cached(response, now);
        return response;
    }

    private List<Map<String, Object>> metrics(LocalDate today, Notes notes) {
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        LocalDateTime prevStart = today.minusDays(1).atStartOfDay();

        List<Map<String, Object>> metrics = new ArrayList<>();
        Map<String, Long> orders = adminStatsRepository.countOrdersByStatus(start, end);
        Map<String, Long> prevOrders = adminStatsRepository.countOrdersByStatus(prevStart, start);
        long total = sum(orders);
        long prevTotal = sum(prevOrders);
        metrics.add(metric("orders", "주문 수", total, "건", prevTotal, true));
        metrics.add(metric("sales", "거래액", adminStatsRepository.sumSales(start, end), "원",
                adminStatsRepository.sumSales(prevStart, start), true));
        metrics.add(metric("reject_rate", "주문 거절률", rate(orders.get("REJECTED"), total), "%",
                rate(prevOrders.get("REJECTED"), prevTotal), false));
        Double delivery = adminStatsRepository.avgDeliveryMinutes(start, end);
        Double prevDelivery = adminStatsRepository.avgDeliveryMinutes(prevStart, start);
        if (delivery != null) {
            metrics.add(metric("delivery_minutes", "평균 배달 시간", round1(delivery), "분",
                    prevDelivery == null ? null : round1(prevDelivery), false));
        }

        // 불만·이탈 신호 (행동 로그)
        Map<String, Long> signals = adminStatsRepository.countActivitiesByType(start, end);
        Map<String, Long> prevSignals = adminStatsRepository.countActivitiesByType(prevStart, start);
        metrics.add(metric("payment_fail", "결제 실패", count(signals, "PAYMENT_FAIL"), "건", count(prevSignals, "PAYMENT_FAIL"), false));
        metrics.add(metric("order_rejected", "거절당한 고객 행동", count(signals, "ORDER_REJECTED"), "건",
                count(prevSignals, "ORDER_REJECTED"), false));
        metrics.add(metric("notification_change", "알림 설정 변경", count(signals, "NOTIFICATION_SETTING_CHANGE"), "건",
                count(prevSignals, "NOTIFICATION_SETTING_CHANGE"), false));

        // 로봇 (지금 기준이라 비교 값 없음)
        Map<String, Long> robots = adminStatsRepository.countRobotsByStatus();
        metrics.add(metric("robots_charging", "복귀·충전 중 로봇", count(robots, "RETURNING") + count(robots, "CHARGING"), "대", null, false));
        metrics.add(metric("robots_maintenance", "정비 중 로봇", count(robots, "MAINTENANCE"), "대", null, false));

        // 이탈 예측 (마지막 실행)
        Optional<ChurnRepository.Run> run = churnService.latestRun();
        if (run.isPresent()) {
            metrics.add(metric("churn_high_risk", "이탈 위험 높음", churnService.highRiskCount(run.get().runId()), "명", null, false));
            List<String> top = new ArrayList<>();
            run.get().importance().keySet().stream()
                    .limit(3)
                    .forEach(name -> top.add(ChurnFeatureLabels.label(name)));
            notes.lines.add("이탈을 가장 잘 가르는 신호: " + String.join(", ", top));
            notes.lines.add(String.format("이탈 예측 모델 %s, AUC %.2f (%s 기준)", run.get().bestModel(), run.get().auc(),
                    run.get().ranAt().toLocalDate()));
        }
        return metrics;
    }

    // ml-python InsightMetric 모양 (snake_case)
    private Map<String, Object> metric(String key, String label, Number value, String unit, Number previous,
            boolean higherIsBetter) {
        Map<String, Object> m = new HashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("value", value);
        m.put("unit", unit);
        m.put("previous", previous);   // null 이면 비교 안 함 (Map.of 는 null 을 못 넣어서 HashMap)
        m.put("higher_is_better", higherIsBetter);
        return m;
    }

    private long sum(Map<String, Long> counts) {
        long total = 0;
        for (Long value : counts.values()) {
            total += value;
        }
        return total;
    }

    private long count(Map<String, Long> counts, String key) {
        Long value = counts.get(key);
        return value == null ? 0 : value;
    }

    private double rate(Long part, long total) {
        if (total == 0 || part == null) {
            return 0;
        }
        return round1(part * 100.0 / total);
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static class Notes {
        private final List<String> lines = new ArrayList<>();
    }

    private record Cached(InsightResponse response, LocalDateTime createdAt) {
    }
}
