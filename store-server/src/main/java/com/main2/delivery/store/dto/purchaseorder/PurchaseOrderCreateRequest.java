package com.main2.delivery.store.dto.purchaseorder;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// [목적] 발주서 초안 만들기: 거래처 1곳 + 품목들
public record PurchaseOrderCreateRequest(
    @NotNull(message = "거래처는 필수입니다.")
    Long supplierId,

    @FutureOrPresent(message = "입고 예정일은 오늘 이후입니다.")
    LocalDate expectedDate,

    @Size(max = 255, message = "메모는 255자 이하입니다.")
    String memo,

    @NotEmpty(message = "품목은 1개 이상입니다.")
    @Size(max = 100, message = "품목은 100개 이하입니다.")
    List<@Valid @NotNull(message = "품목이 비어 있습니다.") PurchaseOrderItemRequest> items
) {
}
