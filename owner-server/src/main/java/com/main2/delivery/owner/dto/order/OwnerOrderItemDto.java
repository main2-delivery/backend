package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderItemEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 주문서의 메뉴 한 줄 (주문 시점 이름·가격)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderItemDto {
    private String menuName;
    private int unitPrice;
    private int quantity;

    public static OwnerOrderItemDto from(OrderItemEntity item) {
        return OwnerOrderItemDto.builder()
                .menuName(item.getMenuName())
                .unitPrice(item.getUnitPrice())
                .quantity(item.getQuantity())
                .build();
    }
}
