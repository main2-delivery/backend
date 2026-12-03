package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.UserEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// 점주 주문서·주문 상세 (주소·요청사항·주문자 표시명만, 고객 전화번호 등 개인정보는 넣지 않음)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderResponseDto {
    private Long orderId;
    private Long storeId;
    private String status;
    private String customerName;    // 주문자 표시명: 닉네임, 없으면 이름 가운데를 가림 (예: 김*수). 새 주문 알림에 표시 (DUDU-96)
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
                .customerName(customerName(order.getUser()))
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

    // 닉네임이 있으면 그대로, 없으면 이름의 가운데 글자를 * 로 (김민수 → 김*수, 이준 → 이*). 둘 다 없으면 "고객"
    static String customerName(UserEntity user) {
        if (user == null) {
            return "고객";
        }
        if (user.getNickname() != null && !user.getNickname().isBlank()) {
            return user.getNickname();
        }
        String name = user.getName();
        if (name == null || name.isBlank()) {
            return "고객";
        }
        name = name.trim();
        if (name.length() == 1) {
            return name;
        }
        if (name.length() == 2) {
            return name.charAt(0) + "*";
        }
        return name.charAt(0) + "*".repeat(name.length() - 2) + name.charAt(name.length() - 1);
    }
}
