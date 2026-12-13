package com.main2.delivery.store.service.tenant;

public interface StoreOwnerChecker {
    boolean isOwner(Long storeId, Long ownerId);
}
