package com.main2.delivery.store.client;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.service.menu.OwnerMenuReader;

import lombok.extern.slf4j.Slf4j;

// [목적] owner-server 내부 API GET /internal/stores/{storeId}/menus 호출 (가입·재복사 때만)
@Slf4j
@Component
public class OwnerServerMenuClient implements OwnerMenuReader {

    private final RestClient restClient;

    public OwnerServerMenuClient(RestClient.Builder builder,
                                 @Value("${internal.owner-base-url}") String ownerBaseUrl,
                                 @Value("${internal.api-key}") String apiKey){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));   // 메뉴가 많을 수 있어 주인 확인보다 조금 길게
        this.restClient = builder.clone()
                .baseUrl(ownerBaseUrl)
                .defaultHeader("X-Internal-Api-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    @Override
    public List<OwnerMenu> findMenus(Long storeId){
        try{
            ApiResponse<List<OwnerMenu>> res = restClient.get()
                    .uri("/internal/stores/{storeId}/menus", storeId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<ApiResponse<List<OwnerMenu>>>(){});
            return (res == null || res.data() == null) ? List.of() : res.data();
        } catch (RestClientException e){
            log.error("메뉴 목록 조회 실패 storeId={} : {}", storeId, e.getMessage());
            throw new BusinessException(StoreErrorCode.MENU_SYNC_FAILED);
        }
    }
}