package com.main2.delivery.owner.dto.kitchen;

import lombok.Getter;
import lombok.NoArgsConstructor;

// 주방 모드 바꾸기 요청 { "mode": "AUTO" } — MANUAL / AUTO / BUSY
@Getter
@NoArgsConstructor
public class KitchenModeRequestDto {
    private String mode;
}
