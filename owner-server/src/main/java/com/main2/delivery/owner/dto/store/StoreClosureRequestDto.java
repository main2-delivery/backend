package com.main2.delivery.owner.dto.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 임시 휴무 등록 요청 (DUDU-98): { "startAt": "2026-12-05T00:00:00", "endAt": "2026-12-05T23:59:00", "reason": "개인 사정" }
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreClosureRequestDto {
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String reason;
}
