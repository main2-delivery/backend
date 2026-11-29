package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

// 주문 내역 목록의 한 줄 (상세는 주문 상세 API 로)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderHistoryItemDto {
    private Long orderId;
    private String status;
    private LocalDateTime orderedAt;
    private int totalPrice;
    private String menuSummary;     // "김치찌개 외 2개"
    private int itemCount;
    private String paymentMethod;

    public static OwnerOrderHistoryItemDto from(OrderEntity order, List<OrderItemEntity> items) {
        String menuSummary = items.isEmpty() ? "" : items.get(0).getMenuName();
        if (items.size() > 1) {
            menuSummary += " 외 " + (items.size() - 1) + "개";
        }
        return OwnerOrderHistoryItemDto.builder()
                .orderId(order.getId())
                .status(order.getStatus().name())
                .orderedAt(order.getCreatedAt())
                .totalPrice(order.getTotalPrice())
                .menuSummary(menuSummary)
                .itemCount(items.size())
                .paymentMethod(order.getPaymentMethod())
                .build();
    }
}
