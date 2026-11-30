package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// 점주 주문서·주문 상세 (주소·요청사항만, 고객 전화번호 등 개인정보는 넣지 않음)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderResponseDto {
    private Long orderId;
    private Long storeId;
    private String status;
    private LocalDateTime orderedAt;
    private LocalDateTime acceptedAt;
    private LocalDateTime cookedAt;
    private LocalDateTime completedAt;
    private LocalDateTime canceledAt;
    private String cancelReason;
    private int menuAmount;
    private int deliveryFee;
    private int totalPrice;
    private String deliveryAddress;
    private String deliveryAddressDetail;
    private String requestNote;
    private String paymentMethod;
    private List<OwnerOrderItemDto> items;

    public static OwnerOrderResponseDto from(OrderEntity order, List<OrderItemEntity> items) {
        List<OwnerOrderItemDto> itemDtos = new ArrayList<>();
        items.forEach(item -> itemDtos.add(OwnerOrderItemDto.from(item)));
        return OwnerOrderResponseDto.builder()
                .orderId(order.getId())
                .storeId(order.getStore().getId())
                .status(order.getStatus().name())
                .orderedAt(order.getCreatedAt())
                .acceptedAt(order.getAcceptedAt())
                .cookedAt(order.getCookedAt())
                .completedAt(order.getCompletedAt())
                .canceledAt(order.getCanceledAt())
                .cancelReason(order.getCancelReason())
                .menuAmount(order.getMenuAmount())
                .deliveryFee(order.getDeliveryFee())
                .totalPrice(order.getTotalPrice())
                .deliveryAddress(order.getDeliveryAddress())
                .deliveryAddressDetail(order.getDeliveryAddressDetail())
                .requestNote(order.getRequestNote())
                .paymentMethod(order.getPaymentMethod())
                .items(itemDtos)
                .build();
    }
}
