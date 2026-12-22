package com.main2.delivery.store.client;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// [목적] ml-python 실사 보정 계산 POST /stock-correction/fit 호출 (DUDU-65)
//  ml-python 은 계산만 하고 아무것도 저장하지 않음. 실패하면 예외 → 부르는 쪽이 기록만 하고 넘어감 (실사 저장은 이미 끝남)
//  주소는 internal.ml-base-url (환경 변수 INTERNAL_MLBASEURL 로 바꿀 수 있음, 없으면 로컬 8090)
@Component
public class StockCorrectionClient {

    private final RestClient restClient;

    public StockCorrectionClient(RestClient.Builder builder,
                                 @Value("${internal.ml-base-url:http://localhost:8090}") String mlBaseUrl,
                                 @Value("${internal.api-key}") String apiKey){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(10));   // 계산은 재료당 1ms 미만, 여유 있게
        this.restClient = builder.clone()
                .baseUrl(mlBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    public FitResult fit(FitRequest request){
        return restClient.post().uri("/stock-correction/fit").body(request).retrieve().body(FitResult.class);
    }

    // ── 요청 ──
    public record FitRequest(Long storeId, List<IngredientIn> ingredients) {
    }

    public record IngredientIn(Long ingredientId, Map<Long, Long> recipe, List<IntervalIn> intervals) {
    }

    public record IntervalIn(LocalDateTime startAt, LocalDateTime endAt, Long actualUsage,
                             Long startStock, Long endStock, Map<Long, Long> sold) {
    }

    // ── 응답 ──
    public record FitResult(Integer modelVersion, List<IngredientOut> ingredients) {
    }

    public record IngredientOut(Long ingredientId, Integer intervalCount, Boolean computed,
                                Double kCommon, Double wastePerDay, List<MenuOut> menus) {
    }

    public record MenuOut(Long menuId, Double k, Double sd, Long recipeQty, Long newQty, Boolean suggest) {
    }
}
