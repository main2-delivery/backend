package com.main2.delivery.owner.dto.kitchen;

import java.util.List;

// 관리자 화면 "조리 시간 모델" (DUDU-116, V30)
// sources: 실제·시연 모델 각각 지금 버전(재학습 전이면 original) + 마지막 재학습 이후 쌓인 완료 주문 수
// autoMinimum: 이 수만큼 쌓이면 자동 재학습, recent: 최근 재학습 기록
public record CookingModelStatusResponseDto(int autoMinimum, int manualMinimum, List<SourceStatus> sources,
        List<CookingModelDto> recent) {

    public record SourceStatus(String source, String activeVersion, long pendingCount) {
    }
}
