package com.main2.delivery.store.dto.inbound;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.main2.delivery.store.repository.InboundItemRow;

// [목적] 입고 품목. 단위당 가격(원/g 등)은 저장하지 않고 금액 ÷ 수량으로 계산 (소수 둘째 자리)
public record InboundItemResponse(
    Long inboundItemId,
    Long ingredientId,
    String ingredientName,
    String unit,
    long quantity,
    long amount,
    BigDecimal unitPrice,
    Long purchaseOrderItemId
) {
    public static InboundItemResponse from(InboundItemRow row){
        BigDecimal unitPrice = BigDecimal.valueOf(row.amount())
                .divide(BigDecimal.valueOf(row.quantity()), 2, RoundingMode.HALF_UP);
        return new InboundItemResponse(row.inboundItemId(), row.ingredientId(), row.ingredientName(), row.unit(),
                row.quantity(), row.amount(), unitPrice, row.purchaseOrderItemId());
    }
}
