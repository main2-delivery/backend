package com.main2.delivery.store.dto.customcolumn;

import com.main2.delivery.store.service.customcolumn.CustomColumnType;
import com.main2.delivery.store.service.customcolumn.CustomUnit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CustomColumnCreateRequest(
    @NotBlank(message = "항목 이름은 필수입니다.")
    @Size(max = 30, message = "항목 이름은 30자 이하입니다.")
    String label,

    @NotNull(message = "항목 타입은 필수입니다.")
    CustomColumnType type,

    CustomUnit unit
) {
    
}
