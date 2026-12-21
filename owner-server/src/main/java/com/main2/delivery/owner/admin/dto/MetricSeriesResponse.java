package com.main2.delivery.owner.admin.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 모니터링 그래프의 서버 하나 선 (#53): points = [시각(초), 값]
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MetricSeriesResponse {
    private String application;     // customer-server / owner-server / delivery-server / store-server
    private List<double[]> points;
}
