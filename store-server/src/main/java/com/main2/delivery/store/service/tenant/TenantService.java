package com.main2.delivery.store.service.tenant;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.tenant.TenantResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.TenantRepository;
import com.main2.delivery.store.service.menu.MenuSyncService;
import com.main2.delivery.store.tenant.CurrentTenant;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service 
@RequiredArgsConstructor 
public class TenantService {
    private static final String SCHEMA_PREFIX = "ddip_store_";
    private static final String STATUS_ACTIVE = "ACTIVE";

    private final TenantRepository tenantRepository;
    private final StoreOwnerChecker storeOwnerChecker;
    private final TenantSchemaMigrator tenantSchemaMigrator;

    private final MenuSyncService menuSyncService;

    public TenantResponse subscribe(Long ownerId, Long storeId){
        if (tenantRepository.existsByStoreId(storeId)){
            throw new BusinessException(StoreErrorCode.TENANT_ALREADY_EXISTS);
        }
        if (!storeOwnerChecker.isOwner(storeId, ownerId)){
            throw new BusinessException(StoreErrorCode.STORE_NOT_OWNER);
        }

        String schemaName = SCHEMA_PREFIX + storeId;

        try{
            tenantSchemaMigrator.migrate(schemaName);
        }catch (Exception e){
            log.error("매장 스키마 마이그레이션 실패 storeId={}, schema={}", storeId, schemaName, e);
            throw new BusinessException(StoreErrorCode.TENANT_MIGRATION_FAILED);
        }

        try{
            tenantRepository.save(storeId, ownerId, schemaName, STATUS_ACTIVE);
        }catch(DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.TENANT_ALREADY_EXISTS);
        }


        // 메뉴 복사본 만들기. 실패해도 가입은 성공 (레시피 화면을 열 때 다시 시도)
        try{
            menuSyncService.syncAll(new CurrentTenant(storeId, schemaName));
        } catch (RuntimeException e){
            log.warn("가입 중 메뉴 복사 실패 storeId={} : {}", storeId, e.getMessage());
        }
        
        return new TenantResponse(storeId, schemaName, STATUS_ACTIVE);
    }
}
