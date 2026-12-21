package com.main2.delivery.common.log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

// 어노테이션의 SpEL 문자열 계산 (#69)
// #파라미터이름 = 메서드 인자, #result = 반환값 (실패 기록일 때는 null)
// 같은 문자열을 매번 해석하지 않게 해석 결과를 캐시 (여러 요청 스레드가 같이 써서 ConcurrentHashMap)
@Slf4j
@Component
public class LogExpressionEvaluator {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNames = new DefaultParameterNameDiscoverer();
    private final Map<String, Expression> cache = new ConcurrentHashMap<>();

    public Object evaluate(String expression, JoinPoint joinPoint, Object result) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                joinPoint.getTarget(), signature.getMethod(), joinPoint.getArgs(), parameterNames);
        context.setVariable("result", result);
        // 식이 틀려도(오타, 없는 필드) 그 값만 null → 나머지 값으로 로그 한 줄은 남김
        try {
            Expression parsed = cache.computeIfAbsent(expression, key -> parser.parseExpression(key));
            return parsed.getValue(context);
        } catch (RuntimeException e) {
            log.warn("로그 SpEL 계산 실패 expression={} : {}", expression, e.getMessage());
            return null;
        }
    }
}