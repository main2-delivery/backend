package com.main2.delivery.store.service.tenant;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.main2.delivery.store.repository.TenantRepository;
import com.main2.delivery.store.repository.TenantRow;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Component 
@RequiredArgsConstructor 
public class TenantMigrationRunner implements ApplicationRunner{
    
    private final TenantRepository tenantRepository;
    private final TenantSchemaMigrator tenantSchemaMigrator;

    @Override
    public void run(ApplicationArguments args){
        List<TenantRow> tenants = tenantRepository.findAllActive();
        List<Long> failed = new ArrayList<>();

        for (TenantRow tenant: tenants){
            try{
                tenantSchemaMigrator.migrate(tenant.schemaName());
            }catch(Exception e){
                // 한 매장이 실패해도 나머지 매장은 계속
                log.error("매장 스키마 마이그레이션 실패 storeId={}, schema={}", tenant.storeId(), tenant.schemaName(), e);
                failed.add(tenant.storeId());
            }
        }

        log.info("매장 스키마 마이그레이션 완료: 전체 {}개, 실패 {}개, {}", tenants.size(), failed.size(), failed);

        // 실패시 서버 시작을 막고 싶다면 아래 주석을 참고
        // if (!failed.isEmpty()) throw new IllegalStateException("매장 마이그레이션 실패: " + failed);
    }
}
