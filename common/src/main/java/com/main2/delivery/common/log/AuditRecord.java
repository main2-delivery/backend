package com.main2.delivery.common.log;

import java.time.LocalDateTime;

// 감사 로그 한 줄 (#69)
public record AuditRecord(Long actorId, String actorRole, String action, String targetType, Long targetId,
        Long storeId, String detail, boolean success, String errorCode, LocalDateTime occurredAt) {
}