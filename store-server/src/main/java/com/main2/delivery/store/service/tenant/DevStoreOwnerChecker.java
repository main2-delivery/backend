package com.main2.delivery.store.service.tenant;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component 
public class DevStoreOwnerChecker implements StoreOwnerChecker{
    
    @Override
    public boolean isOwner(Long storeId, Long ownerId){
        log.warn("[개발용] 가게 주인 확인을 건너뜀 storeId={}, ownerId={}", storeId, ownerId);
        return true;
    }
}
