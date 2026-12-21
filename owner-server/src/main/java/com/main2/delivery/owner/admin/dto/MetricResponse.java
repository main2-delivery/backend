package com.main2.delivery.owner.admin.dto;

import java.util.List;

import com.main2.delivery.owner.admin.MetricQuery;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 모니터링 그래프 하나 (#53)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MetricResponse {
    private String key;             // requests / latency / errors / heap / db-pool / cpu
    private String label;
    private String unit;
    private long stepSeconds;       // 점 간격
    private List<MetricSeriesResponse> series;

    public static MetricResponse from(MetricQuery query, long stepSeconds, List<MetricSeriesResponse> series) {
        return MetricResponse.builder()
                .key(query.key())
                .label(query.label())
                .unit(query.unit())
                .stepSeconds(stepSeconds)
                .series(series)
                .build();
    }
}
