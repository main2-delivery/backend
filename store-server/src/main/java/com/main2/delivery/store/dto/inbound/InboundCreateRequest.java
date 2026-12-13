package com.main2.delivery.store.dto.inbound;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

// [목적] 직접 입고 (발주서 없이). 거래처는 비워도 됨 (시장에서 산 것 등)
public record InboundCreateRequest(
    Long supplierId,

    @PastOrPresent(message = "입고 시각은 미래일 수 없습니다.")
    LocalDateTime receivedAt,       // 비우면 지금

    @Size(max = 255, message = "메모는 255자 이하입니다.")
    String memo,

    @NotEmpty(message = "품목은 1개 이상입니다.")
    @Size(max = 100, message = "품목은 100개 이하입니다.")
    List<@Valid @NotNull(message = "품목이 비어 있습니다.") InboundItemRequest> items
) {
}
