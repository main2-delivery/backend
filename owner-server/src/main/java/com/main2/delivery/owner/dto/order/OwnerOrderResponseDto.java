package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.owner.service.kitchen.AutoAction;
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

    // 조리 시간 추천 (DUDU-118). 매장 예측 대기가 끝나도 추천이 없으면 직접 선택
    private Integer recommendedMinutes;      // 추천 조리 시간(분, 매장 모델은 1분 단위)
    private String recommendDecision;        // MANUAL(기본) / AUTO_ELIGIBLE(자동 접수) / REVIEW(자동 모드 60분 초과) / RESTRICTED(바쁨 모드 폭주)
    private String recommendSource;          // MODEL(ml-python) / STATS(가게 통계로 대신) / NONE
    private String acceptedKind;             // MANUAL(점주 접수) / AUTO(자동 접수, DUDU-119)
    private Integer cookingOrderCount;       // 예측 때 조리 중이던 주문 수 (자동 거절 이유 표시용: 10건 이상이면 주문 폭주)
    // 매장 학습 적용 주문 (DUDU-116 매장별 학습): true 면 점주가 시간을 바꿀 수 없고 recommendedMinutes 로만 접수
    private boolean storeLearned;
    private Long predictionWaitMillis;       // 매장 예측 대기 잔여 시간. 만료 시 장애 대체 접수 허용
    private String autoAction;               // 예약된 자동 처리 ACCEPT / REJECT (접수 대기 중일 때만)
    private LocalDateTime autoActionAt;      // 자동 처리 예정 시각. 화면 팝업 카운트다운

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

    // 예측 기록을 붙임 (없으면 그대로). 자동 처리 예약은 아직 접수 대기(PENDING)일 때만
    public OwnerOrderResponseDto withPrediction(CookingPredictionEntity prediction, AutoAction.Plan plan) {
        return withPrediction(prediction, plan, 0);
    }

    public OwnerOrderResponseDto withPrediction(CookingPredictionEntity prediction, AutoAction.Plan plan, long waitMillis) {
        this.predictionWaitMillis = prediction == null && waitMillis > 0 ? waitMillis : null;
        if (prediction != null) {
            boolean show = plan != null && "PENDING".equals(status);
            this.autoAction = show ? plan.kind().name() : null;
            this.autoActionAt = show ? plan.at() : null;
            this.recommendedMinutes = prediction.getDisplayMinutes();
            this.storeLearned = learned(prediction);
            Object cooking = prediction.getFeatures() == null ? null : prediction.getFeatures().get("cooking_order_count");
            this.cookingOrderCount = cooking instanceof Number n ? n.intValue() : null;
            this.recommendDecision = prediction.getDecision() == null ? null : prediction.getDecision().name();
            this.recommendSource = prediction.getSource().name();
            this.acceptedKind = prediction.getAcceptedKind() == null ? null : prediction.getAcceptedKind().name();
        }
        return this;
    }

    // 매장 모델(ml-python 매장 학습, 버전 store-…)로 예측한 주문
    public static boolean learned(CookingPredictionEntity prediction) {
        return prediction != null && prediction.getModelVersion() != null && prediction.getModelVersion().startsWith("store-");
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
