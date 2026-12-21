package com.main2.delivery.common.log;

import java.time.LocalDateTime;

// 행동 로그 한 줄 (#69). 요청 스레드에서 다 채운 뒤 큐로 넘김 (전용 스레드는 값만 씀)
public record ActivityRecord(Long userId, ActivityType type, Long targetId, String detail, LocalDateTime occurredAt) {
}