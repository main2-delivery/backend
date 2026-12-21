package com.main2.delivery.common.log;

import java.time.LocalDateTime;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.LoginUser;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// @AuditLog 가 붙은 메서드의 성공·실패를 감사 로그로 (#69)
// 실행자: 로그인 사용자, 없으면 SYSTEM (스케줄러·서버 간 호출)
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${ddip.log.mode:OFF}' != 'OFF'")
public class AuditLogAspect {

    private static final int DETAIL_MAX = 2_000;
    private static final String SYSTEM = "SYSTEM";

    private final AuditLogWriter auditLogWriter;
    private final LogExpressionEvaluator evaluator;
    private final LogValueFormatter formatter;

    @AfterReturning(pointcut = "@annotation(audit)", returning = "result")
    public void afterSuccess(JoinPoint joinPoint, AuditLog audit, Object result) {
        record(joinPoint, audit, result, true, null);
    }

    @AfterThrowing(pointcut = "@annotation(audit)", throwing = "error")
    public void afterFailure(JoinPoint joinPoint, AuditLog audit, Throwable error) {
        String errorCode = error instanceof BusinessException business
                ? business.getErrorCode().name()
                : error.getClass().getSimpleName();
        record(joinPoint, audit, null, false, errorCode);
    }

    private void record(JoinPoint joinPoint, AuditLog audit, Object result, boolean success, String errorCode) {
        try {
            LoginUser user = CurrentUser.get();
            Long actorId = user == null ? null : user.id();
            String actorRole = user == null ? SYSTEM : user.role().name();
            Long targetId = formatter.toId(evaluator.evaluate(audit.targetId(), joinPoint, result));
            Long storeId = formatter.toId(evaluator.evaluate(audit.storeId(), joinPoint, result));
            String detail = formatter.toDetail(evaluator.evaluate(audit.detail(), joinPoint, result), DETAIL_MAX);
            auditLogWriter.write(new AuditRecord(actorId, actorRole, audit.action(), audit.targetType(),
                    targetId, storeId, detail, success, errorCode, LocalDateTime.now()));
        } catch (RuntimeException e) {
            log.warn("감사 로그 기록 실패 action={} : {}", audit.action(), e.getMessage());
        }
    }
}