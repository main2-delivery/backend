package com.main2.delivery.store.repository;

import com.main2.delivery.store.service.customcolumn.CustomColumnType;
import com.main2.delivery.store.service.customcolumn.CustomUnit;

public record CustomColumnRow(Long customColumnId, String label, CustomColumnType type, CustomUnit unit) {
    
    // [목적] 항목 번호 --> ingredient 표의 실제 컬럼 이름. 숫자로만 만들어서 SQL에 넣어도 안전
    public static String columnName(Long customColumnId){
        return "cf_" + customColumnId;
    }
}
