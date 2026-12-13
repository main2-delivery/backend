package com.main2.delivery.store.repository;

public record TenantRow(Long storeId, Long ownerId, String schemaName, String status) {

    public boolean isActive(){
        return "ACTIVE".equals(status);
    }
    
}
