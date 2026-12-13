package com.main2.delivery.store.dto.customcolumn;

import com.main2.delivery.store.repository.CustomColumnRow;
import com.main2.delivery.store.service.customcolumn.CustomColumnType;
import com.main2.delivery.store.service.customcolumn.CustomUnit;

public record CustomColumnResponse(Long customColumnId, String label, CustomColumnType type, CustomUnit unit, String unitLabel) {
    
    public static CustomColumnResponse from(CustomColumnRow row){
        String unitLabel = (row.unit() == null) ? null : row.unit().getLabel();
        return new CustomColumnResponse(row.customColumnId(), row.label(), row.type(), row.unit(), unitLabel); 
    }
}
