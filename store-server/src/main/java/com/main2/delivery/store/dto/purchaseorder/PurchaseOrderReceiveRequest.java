package com.main2.delivery.store.dto.purchaseorder;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

// [목적] 발주서로 입고 (송장 1장). 일부 품목만, 일부 양만 받아도 됨 (부분 입고)
public record PurchaseOrderReceiveRequest(
    @PastOrPresent(message = "입고 시각은 미래일 수 없습니다.")
    LocalDateTime receivedAt,       // 비우면 지금

    @Size(max = 255, message = "메모는 255자 이하입니다.")
    String memo,

    @NotEmpty(message = "품목은 1개 이상입니다.")
    @Size(max = 100, message = "품목은 100개 이하입니다.")
    List<@Valid @NotNull(message = "품목이 비어 있습니다.") ReceiveItemRequest> items
) {
}
