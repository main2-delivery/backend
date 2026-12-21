package com.main2.delivery.owner.admin;

import java.util.Arrays;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;

// 관리자 모니터링 그래프 (#53). 화면은 이름(key)만 보내고 PromQL은 서버에만 둠
// (아무 질의나 받으면 무거운 질의로 Prometheus를 괴롭힐 수 있음)
// 서버 구분은 각 서버가 붙여 보내는 application 라벨 (management.metrics.tags)
// $F = 요청 수·응답 시간에서 뺄 주소: /actuator(수집용), SSE(연결 하나가 수십 분짜리 요청이라 p95가 튐)
public enum MetricQuery {
    REQUESTS("requests", "초당 요청", "건/초",
            "sum by (application) (rate(http_server_requests_seconds_count{$F}[1m]))"),
    LATENCY_P95("latency", "응답 시간 p95", "ms",
            "1000 * histogram_quantile(0.95, sum by (application, le) (rate(http_server_requests_seconds_bucket{$F}[1m])))"),
    ERROR_RATE("errors", "5xx 비율", "%",
            "100 * sum by (application) (rate(http_server_requests_seconds_count{$F,status=~\"5..\"}[1m]))"
                    + " / sum by (application) (rate(http_server_requests_seconds_count{$F}[1m]))"),
    HEAP("heap", "JVM 힙 사용", "MB",
            "sum by (application) (jvm_memory_used_bytes{area=\"heap\"}) / 1024 / 1024"),
    DB_POOL("db-pool", "DB 커넥션 사용 중", "개",
            "sum by (application) (hikaricp_connections_active)"),
    CPU("cpu", "CPU 사용률", "%",
            "100 * max by (application) (process_cpu_usage)");

    private static final String FILTER = "uri!~\"/actuator.*|.*stream.*\"";

    private final String key;
    private final String label;
    private final String unit;
    private final String promql;

    MetricQuery(String key, String label, String unit, String promql) {
        this.key = key;
        this.label = label;
        this.unit = unit;
        this.promql = promql.replace("$F", FILTER);
    }

    // 화면이 보낸 이름 → 질의. 없는 이름이면 400
    public static MetricQuery fromKey(String key) {
        return Arrays.stream(values())
                .filter(query -> query.key.equals(key))
                .findFirst()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT));
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public String unit() {
        return unit;
    }

    public String promql() {
        return promql;
    }
}
