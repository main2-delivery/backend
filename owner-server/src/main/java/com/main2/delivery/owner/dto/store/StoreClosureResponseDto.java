package com.main2.delivery.owner.dto.store;

import com.main2.delivery.core.entity.StoreClosureEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 임시 휴무 한 건 (DUDU-98). active = 지금 휴무 중인지 (화면에서 "진행 중" 표시·해제 문구용)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreClosureResponseDto {
    private Long closureId;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String reason;
    private boolean active;

    public static StoreClosureResponseDto from(StoreClosureEntity closure, LocalDateTime now) {
        return StoreClosureResponseDto.builder()
                .closureId(closure.getId())
                .startAt(closure.getStartAt())
                .endAt(closure.getEndAt())
                .reason(closure.getReason())
                .active(closure.isActiveAt(now))
                .build();
    }
}
