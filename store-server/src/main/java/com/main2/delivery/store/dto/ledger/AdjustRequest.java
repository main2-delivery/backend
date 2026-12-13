package com.main2.delivery.store.dto.ledger;

import com.main2.delivery.store.service.ledger.AdjustReason;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

// [목적] 조정 요청: 점주가 실제로 센 수량 + 사유. 차이는 서버가 계산
public record AdjustRequest(
    @NotNull(message = "실제 수량은 필수입니다.")
    @PositiveOrZero(message = "실제 수량은 0 이상입니다.")
    Long actualStock,

    @NotNull(message = "조정 사유는 필수입니다.")
    AdjustReason reason
) {
    
}
