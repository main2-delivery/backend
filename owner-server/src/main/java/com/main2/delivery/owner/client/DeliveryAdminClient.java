package com.main2.delivery.owner.client;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.internal.InternalApiKeyFilter;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.admin.dto.AdminWeatherResponse;
import com.main2.delivery.owner.exception.OwnerErrorCode;

import lombok.extern.slf4j.Slf4j;

// 관리자 화면 → 배달 서버 설정 호출 (#53). 조회는 같은 DB를 직접 읽고, 배달 서버 메모리 설정을 바꿀 때만 이걸 씀
// MQ가 아니라 REST인 이유: 관리자가 결과를 바로 받아야 하는 명령·조회라서 (배달 서버가 꺼져 있으면 나중에 처리될 게 아니라 바로 실패를 보여줘야 함)
// 실패 처리
//   - 배달 서버가 400 (없는 배차 방식 이름 등) → 400 그대로
//   - 꺼져 있음·2초 넘게 응답 없음 → 503 (관리자 화면에 "배달 서버 연결 안 됨" 표시)
@Slf4j
@Component
public class DeliveryAdminClient {

    // 배달 서버 응답 { success, data: "HUNGARIAN", error } 를 그대로 받기 위한 타입 정보 (제네릭이라 이렇게 넘김)
    private static final ParameterizedTypeReference<ApiResponse<String>> STRING_RESPONSE =
            new ParameterizedTypeReference<>() {
            };
    private static final ParameterizedTypeReference<ApiResponse<AdminWeatherResponse>> WEATHER_RESPONSE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;

    public DeliveryAdminClient(RestClient.Builder builder,
            @Value("${internal.delivery-base-url}") String deliveryBaseUrl,
            @Value("${internal.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = builder.clone()
                .baseUrl(deliveryBaseUrl)
                .defaultHeader(InternalApiKeyFilter.HEADER, apiKey)
                .requestFactory(factory)
                .build();
    }

    public String getDispatchStrategy() {
        return call(() -> restClient.get()
                .uri("/internal/admin/dispatch/strategy")
                .retrieve()
                .body(STRING_RESPONSE));
    }

    public String changeDispatchStrategy(String method) {
        return call(() -> restClient.put()
                .uri(uriBuilder -> uriBuilder.path("/internal/admin/dispatch/strategy")
                        .queryParam("method", method)
                        .build())
                .retrieve()
                .body(STRING_RESPONSE));
    }

    // 날씨 (#127): 지금 날씨 + 자동(기상청)/수동
    public AdminWeatherResponse getWeather() {
        return call(() -> restClient.get()
                .uri("/internal/admin/weather")
                .retrieve()
                .body(WEATHER_RESPONSE));
    }

    // weather = CLEAR / RAIN / SNOW / STORM (수동 고정) 또는 AUTO (기상청 실황 따르기)
    public AdminWeatherResponse changeWeather(String weather) {
        return call(() -> restClient.put()
                .uri(uriBuilder -> uriBuilder.path("/internal/admin/weather")
                        .queryParam("weather", weather)
                        .build())
                .retrieve()
                .body(WEATHER_RESPONSE));
    }

    // 호출 공통: 응답에서 data 만 꺼내고, 실패를 우리 에러 코드로 바꿈
    // 응답 data 타입이 문자열(배차 방식)·객체(날씨)로 달라서 제네릭 T
    private <T> T call(Supplier<ApiResponse<T>> request) {
        try {
            ApiResponse<T> response = request.get();
            if (response == null || !response.success()) {
                throw new BusinessException(OwnerErrorCode.DELIVERY_SERVER_UNAVAILABLE);
            }
            return response.data();
        } catch (HttpClientErrorException e) {   // 4xx: 요청 값이 잘못됨
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT);
        } catch (RestClientException e) {        // 연결 실패·타임아웃·5xx
            log.warn("배달 서버 관리자 호출 실패 : {}", e.getMessage());
            throw new BusinessException(OwnerErrorCode.DELIVERY_SERVER_UNAVAILABLE);
        }
    }
}
