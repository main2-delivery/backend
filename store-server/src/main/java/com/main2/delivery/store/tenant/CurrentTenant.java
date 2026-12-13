package com.main2.delivery.store.tenant;

import java.util.regex.Pattern;

// 이번 요청이 다루는 매장. storeId는 로그, 검증용 // schemaName은 쿼리를 보낼 곳
public record CurrentTenant(Long storeId, String schemaName) {
    
    // 스카미 이름은 SQL에 문자열로 들어가므로 형식을 강제 (SQL 주입 방지)
    private static final Pattern SCHEMA_PATTERN = Pattern.compile("ddip_store_\\d+");

    public CurrentTenant {
        if (storeId == null || schemaName == null || !SCHEMA_PATTERN.matcher(schemaName).matches()){
            throw new IllegalArgumentException("잘못된 매장 정보: storeId=" + storeId + ", schema=" + schemaName);
        }
    }
}
