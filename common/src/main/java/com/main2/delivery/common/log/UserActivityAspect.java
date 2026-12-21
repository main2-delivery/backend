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

// @UserActivity 가 붙은 메서드의 성공·실패를 행동 로그로 (#69)
// 기록 실패는 경고만 남기고 삼킴 → 원래 기능(응답·예외 전달)에 영향 없음
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${ddip.log.mode:OFF}' != 'OFF'")
public class UserActivityAspect {

    private static final int DETAIL_MAX = 500;

    private final ActivityLogWriter activityLogWriter;
    private final LogExpressionEvaluator evaluator;
    private final LogValueFormatter formatter;

    @AfterReturning(pointcut = "@annotation(activity)", returning = "result")
    public void afterSuccess(JoinPoint joinPoint, UserActivity activity, Object result) {
        record(joinPoint, activity, activity.type(), result, null);
    }

    // 예외는 그대로 위로 전달됨 (여기서는 기록만)
    @AfterThrowing(pointcut = "@annotation(activity)", throwing = "error")
    public void afterFailure(JoinPoint joinPoint, UserActivity activity, Throwable error) {
        String errorCode = error instanceof BusinessException business
                ? business.getErrorCode().name()
                : error.getClass().getSimpleName();
        record(joinPoint, activity, activity.failType(), null, errorCode);
    }

    private void record(JoinPoint joinPoint, UserActivity activity, ActivityType type, Object result, String errorCode) {
        if (type == ActivityType.NONE) {
            return;
        }

        if (!activity.condition().isBlank()
                && !Boolean.TRUE.equals(evaluator.evaluate(activity.condition(), joinPoint, result))) {
            return;   // 조건이 false거나 계산 실패면 안 남김
        }
                
        try {
            Long userId = resolveUserId(joinPoint, activity, result);
            if (userId == null) {
                return;   // 누구 행동인지 모르면 학습에 못 씀
            }
            Long targetId = formatter.toId(evaluator.evaluate(activity.targetId(), joinPoint, result));
            String detail = errorCode != null
                    ? errorCode
                    : formatter.toDetail(evaluator.evaluate(activity.detail(), joinPoint, result), DETAIL_MAX);
            activityLogWriter.write(new ActivityRecord(userId, type, targetId, detail, LocalDateTime.now()));
        } catch (RuntimeException e) {
            log.warn("행동 로그 기록 실패 type={} : {}", type, e.getMessage());
        }
    }

    // 로그인 고객이면 그 id (요청 스레드라 여기서 꺼낼 수 있음), 아니면 어노테이션의 userId SpEL
    private Long resolveUserId(JoinPoint joinPoint, UserActivity activity, Object result) {
        LoginUser user = CurrentUser.get();
        if (user != null && user.isCustomer()) {
            return user.id();
        }
        return formatter.toId(evaluator.evaluate(activity.userId(), joinPoint, result));
    }
}