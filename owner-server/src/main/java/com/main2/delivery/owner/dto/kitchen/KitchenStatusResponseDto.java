package com.main2.delivery.owner.dto.kitchen;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.StoreKitchenEntity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

// 가게 주방 상태 (DUDU-119). mode: MANUAL / AUTO / BUSY
// scheduledCount: 이번에 모드를 바꾸면서 자동 접수·거절을 예약한 대기 주문 수 (조회·같은 모드는 0)
@Getter
@Builder
@AllArgsConstructor
public class KitchenStatusResponseDto {
    private Long storeId;
    private String mode;
    private LocalDateTime modeChangedAt;
    private int scheduledCount;

    public static KitchenStatusResponseDto from(StoreKitchenEntity kitchen, int scheduledCount) {
        return KitchenStatusResponseDto.builder()
                .storeId(kitchen.getStoreId())
                .mode(kitchen.getKitchenMode().name())
                .modeChangedAt(kitchen.getModeChangedAt())
                .scheduledCount(scheduledCount)
                .build();
    }
}
