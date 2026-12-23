package com.main2.delivery.store.client;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// [목적] ml-python 자동 발주 계산 POST /auto-order/plan 호출 (DUDU-42)
//  ml-python 이 가게 데이터로 LightGBM 을 학습·예측하고 발주량까지 계산. 아무것도 저장하지 않음 (모델은 그날 메모리에만)
//  실패하면 예외 → 부르는 쪽이 기록만 하고 넘어감 (다음 차감 때 다시)
@Component
public class AutoOrderClient {

    private final RestClient restClient;

    public AutoOrderClient(RestClient.Builder builder,
                           @Value("${internal.ml-base-url:http://localhost:8090}") String mlBaseUrl,
                           @Value("${internal.api-key}") String apiKey){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(20));   // 그날 첫 계산은 가게 모델 학습 포함 (2년치·재료 30개 약 2초)
        this.restClient = builder.clone()
                .baseUrl(mlBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    public PlanResult plan(PlanRequest request){
        return restClient.post().uri("/auto-order/plan").body(request).retrieve().body(PlanResult.class);
    }

    // ── 요청 ──
    public record PlanRequest(Long storeId, LocalDate today, List<Closure> closures, List<IngredientIn> ingredients) {
    }

    public record Closure(LocalDate start, LocalDate end) {
    }

    // usage: usageStart 부터 어제까지 하루 사용량 (주문 차감 − 취소 복원). plan=false 면 학습에만 씀
    public record IngredientIn(Long ingredientId, List<Double> usage, LocalDate usageStart, double stock, double incoming,
                               double safetyStock, double packQty, int horizonDays, boolean plan) {
    }

    // ── 응답 ──
    public record PlanResult(Integer modelVersion, String modelAction, LocalDate modelTrainedOn, List<IngredientPlan> ingredients) {
    }

    public record IngredientPlan(Long ingredientId, String method, Integer historyDays, List<Double> daily,
                                 Double forecastTotal, Double orderQty, Integer packCount) {
    }
}
