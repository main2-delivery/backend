package com.main2.delivery.owner.service.store;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.dto.store.StoreOwnerResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class StoreOwnerQueryService {
    private final StoreRepository storeRepository;

    // 처음 가입을 위한 검증용 가게의 점주 ID 조회
    @Transactional(readOnly = true)
    public StoreOwnerResponseDto findOwner(Long storeId){
        StoreEntity storeEntity = storeRepository.findById(storeId).orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_NOT_FOUND));

        Long ownerId = (storeEntity.getOwner() == null) ? null : storeEntity.getOwner().getId();
        return new StoreOwnerResponseDto(ownerId);
    }
}
