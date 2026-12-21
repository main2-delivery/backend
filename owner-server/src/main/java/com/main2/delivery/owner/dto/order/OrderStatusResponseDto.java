package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 접수·거절·조리 완료 결과 (SSE order-status 이벤트의 data 로도 사용)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderStatusResponseDto {
    private Long orderId;
    private String status;
    private Integer cookingMinutes;
    private LocalDateTime estimatedReadyAt;
    private String reason;

    public static OrderStatusResponseDto from(OrderEntity order, Integer cookingMinutes) {
        return from(order, cookingMinutes, 1);
    }

    // speed: 시연 배속 (DUDU-58, 1이면 실제 속도)
    public static OrderStatusResponseDto from(OrderEntity order, Integer cookingMinutes, double speed) {
        LocalDateTime readyAt = OwnerOrderResponseDto.readyAt(order.getAcceptedAt(), cookingMinutes, speed);
        return OrderStatusResponseDto.builder()
                .orderId(order.getId())
                .status(order.getStatus().name())
                .cookingMinutes(cookingMinutes)
                .estimatedReadyAt(readyAt)
                .reason(order.getCancelReason())
                .build();
    }
}
