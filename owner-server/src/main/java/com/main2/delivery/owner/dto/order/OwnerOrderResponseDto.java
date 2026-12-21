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
    private Integer cookingMinutes;           // 접수 때 고른 조리 예상 시간(분). 새로고침해도 유지되도록 서버에 저장 (DUDU-86)
    private LocalDateTime estimatedReadyAt;   // 조리 완료 예상 시각 = 접수 시각 + 조리 예상 시간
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
        return from(order, items, 1);
    }

    // speed: 시연 배속 (DUDU-58, 1이면 실제 속도)
    public static OwnerOrderResponseDto from(OrderEntity order, List<OrderItemEntity> items, double speed) {
        List<OwnerOrderItemDto> itemDtos = new ArrayList<>();
        items.forEach(item -> itemDtos.add(OwnerOrderItemDto.from(item)));
        return OwnerOrderResponseDto.builder()
                .orderId(order.getId())
                .storeId(order.getStore().getId())
                .status(order.getStatus().name())
                .customerName(customerName(order.getUser()))
                .orderedAt(order.getCreatedAt())
                .acceptedAt(order.getAcceptedAt())
                .cookingMinutes(order.getCookingMinutes())
                .estimatedReadyAt(estimatedReadyAt(order, speed))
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

    // 접수 시각과 조리 예상 시간이 둘 다 있을 때만 계산 (접수 전·V11 전 주문은 null)
    static LocalDateTime estimatedReadyAt(OrderEntity order) {
        return estimatedReadyAt(order, 1);
    }

    static LocalDateTime estimatedReadyAt(OrderEntity order, double speed) {
        return readyAt(order.getAcceptedAt(), order.getCookingMinutes(), speed);
    }

    // 조리 완료 예정 시각 = 접수 시각 + 조리 시간 ÷ 배속 (SimulationSpeed.toReal 과 같은 계산, 배속 20이면 15분 → 45초)
    // cooking_minutes 는 점주가 고른 가상 분 그대로 저장하고 시각만 실제로. 1보다 작은 배속은 1로 (느려지지 않게)
    public static LocalDateTime readyAt(LocalDateTime acceptedAt, Integer cookingMinutes, double speed) {
        if (acceptedAt == null || cookingMinutes == null) {
            return null;
        }
        long seconds = Math.round(cookingMinutes * 60 / Math.max(1, speed));
        return acceptedAt.plusSeconds(seconds);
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
