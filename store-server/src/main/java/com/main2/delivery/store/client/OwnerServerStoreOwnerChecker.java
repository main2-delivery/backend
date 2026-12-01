package com.main2.delivery.store.client;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.service.tenant.StoreOwnerChecker;

import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Component 
public class OwnerServerStoreOwnerChecker implements StoreOwnerChecker{
    
    record StoreOwnerResponse(Long ownerId){
    }

    private final RestClient restClient;

    public OwnerServerStoreOwnerChecker(RestClient.Builder builder,
                                        @Value("${internal.owner-base-url}") String ownerBaseUrl,
                                        @Value("${internal.api-key}") String apiKey){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = builder
                    .baseUrl(ownerBaseUrl)
                    .defaultHeader("X-Internal-Api-Key", apiKey)
                    .requestFactory(factory)
                    .build();
                                        }


    @Override
    public boolean isOwner(Long storeId, Long ownerId){
        try{
            ApiResponse<StoreOwnerResponse> res = restClient.get()
                    .uri("/internal/stores/{storeId}/owner", storeId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<ApiResponse<StoreOwnerResponse>>(){});

            Long realOwnerId = (res == null || res.data() == null) ? null : res.data().ownerId();

            return ownerId.equals(realOwnerId);
        }catch (HttpClientErrorException.NotFound e){
            return false;
        } catch(RestClientException e){
            log.error("가게 주인 확인 실패 storeId={} : {}", storeId, e.getMessage());
            throw new BusinessException(StoreErrorCode.STORE_OWNER_CHECK_FAILED);
        }
    }




}
