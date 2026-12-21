package com.main2.delivery.owner.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.owner.admin.dto.MetricSeriesResponse;
import com.main2.delivery.owner.exception.OwnerErrorCode;

import lombok.extern.slf4j.Slf4j;

// Prometheus 범위 질의 (#53 관리자 모니터링). 로컬: docker ddip-prometheus, 배포: infra EC2 (사설 IP, 보안그룹 app → 9090)
// REST인 이유: 화면이 결과를 바로 받아야 하는 조회 (통신 방식 결정표 기준)
@Slf4j
@Component
public class PrometheusClient {

    private final RestClient restClient;

    public PrometheusClient(RestClient.Builder builder,
            @Value("${ddip.monitoring.prometheus-base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    // 서버별 선. 값이 NaN(요청이 없어 0으로 나눔 등)인 점은 뺌
    public List<MetricSeriesResponse> queryRange(String promql, long start, long end, long step) {
        try {
            PromResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/query_range")
                            .queryParam("query", "{query}")   // 중괄호·따옴표가 든 PromQL을 제대로 인코딩하려고 변수로
                            .queryParam("start", start)
                            .queryParam("end", end)
                            .queryParam("step", step)
                            .build(Map.of("query", promql)))
                    .retrieve()
                    .body(PromResponse.class);
            List<MetricSeriesResponse> result = new ArrayList<>();
            if (response == null || response.data() == null || response.data().result() == null) {
                return result;
            }
            for (PromSeries series : response.data().result()) {
                List<double[]> points = new ArrayList<>();
                for (List<Object> value : series.values()) {
                    double v = Double.parseDouble(String.valueOf(value.get(1)));
                    if (Double.isFinite(v)) {
                        points.add(new double[] {((Number) value.get(0)).doubleValue(), v});
                    }
                }
                String application = series.metric() == null ? "unknown" : series.metric().getOrDefault("application", "unknown");
                result.add(MetricSeriesResponse.builder()
                        .application(application)
                        .points(points)
                        .build());
            }
            return result;
        } catch (RestClientException e) {
            log.warn("Prometheus 질의 실패 : {}", e.getMessage());
            throw new BusinessException(OwnerErrorCode.MONITORING_UNAVAILABLE);
        }
    }

    // Prometheus 응답 모양 {status, data: {resultType, result: [{metric: {...}, values: [[시각, "값"], ...]}]}}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record PromResponse(String status, PromData data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PromData(String resultType, List<PromSeries> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PromSeries(Map<String, String> metric, List<List<Object>> values) {
    }
}
