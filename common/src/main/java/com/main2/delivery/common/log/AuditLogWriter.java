package com.main2.delivery.common.log;

import java.sql.Timestamp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

// 감사 로그 저장 (#69). 양이 적고 빠지면 안 돼서 바로 저장
// 컨트롤러 메서드가 끝난 뒤(트랜잭션 커밋 후) 불려서 원래 트랜잭션과 섞이지 않음
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${ddip.log.mode:OFF}' != 'OFF'")
public class AuditLogWriter {

    private static final String INSERT_SQL =
            "INSERT INTO audit_log (actor_id, actor_role, action, target_type, target_id, store_id, detail, success, error_code, occurred_at)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;

    public void write(AuditRecord record) {
        jdbcTemplate.update(INSERT_SQL,
                record.actorId(),
                record.actorRole(),
                record.action(),
                record.targetType(),
                record.targetId(),
                record.storeId(),
                record.detail(),
                record.success(),
                record.errorCode(),
                Timestamp.valueOf(record.occurredAt()));
    }
}