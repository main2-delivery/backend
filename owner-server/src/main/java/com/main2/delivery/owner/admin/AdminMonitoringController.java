package com.main2.delivery.owner.admin;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.MetricResponse;
import com.main2.delivery.owner.client.PrometheusClient;

import lombok.RequiredArgsConstructor;

// 관리자 모니터링 (#53). /api/owner/admin/** 라 관리자만
// 정해 둔 지표만, 최근 5~180분. 점은 최대 약 120개 (간격 = max(15초, 기간/120))
// 15초보다 촘촘하면 배포 수집 주기(15초)보다 짧아 의미가 없음
// 전달만 하는 거라 서비스 없이 클라이언트를 바로 씀 (로직이 생기면 서비스로 뺌)
@RestController
@RequestMapping("/api/owner/admin")
@RequiredArgsConstructor
public class AdminMonitoringController {

    private final PrometheusClient prometheusClient;

    @GetMapping("/metrics/{name}")
    public ApiResponse<MetricResponse> metric(@PathVariable String name, @RequestParam(defaultValue = "15") int minutes) {
        MetricQuery query = MetricQuery.fromKey(name);
        int safeMinutes = Math.max(5, Math.min(minutes, 180));
        long end = Instant.now().getEpochSecond();
        long start = end - safeMinutes * 60L;
        long step = Math.max(15, safeMinutes * 60L / 120);
        return ApiResponse.ok(MetricResponse.from(query, step, prometheusClient.queryRange(query.promql(), start, end, step)));
    }
}
