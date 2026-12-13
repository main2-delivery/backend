package com.main2.delivery.store.service.customcolumn;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter 
@RequiredArgsConstructor 
public enum CustomColumnType {
    TEXT("VARCHAR(255)"),
    NUMBER("DECIMAL(15, 3)"),
    DATE("DATE");

    private final String sqlType;
}
