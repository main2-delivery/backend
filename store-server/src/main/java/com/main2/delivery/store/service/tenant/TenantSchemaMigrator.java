package com.main2.delivery.store.service.tenant;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component 
@RequiredArgsConstructor 
public class TenantSchemaMigrator {
    
    private static final String TENANT_LOCATION = "classpath:db/migration/tenant";

    private final DataSource dataSource;

    public void migrate(String schemaName){
        Flyway.configure()
                .dataSource(dataSource)
                .schemas(schemaName)
                .locations(TENANT_LOCATION)
                .load()
                .migrate();
    }

    

}
