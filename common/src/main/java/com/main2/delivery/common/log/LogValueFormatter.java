package com.main2.delivery.common.log;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

// SpEL 결과를 테이블 값으로 바꿈 (#69)
@Component
@RequiredArgsConstructor
public class LogValueFormatter {

    private final JsonMapper jsonMapper;

    // 숫자·숫자 문자열 → Long, 그 외 null
    public Long toId(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    // 문자·숫자·enum은 그대로, 객체는 JSON. 길이 제한
    public String toDetail(Object value, int maxLength) {
        if (value == null) {
            return null;
        }
        String text;
        if (value instanceof CharSequence || value instanceof Number || value instanceof Boolean || value instanceof Enum<?>) {
            text = value.toString();
        } else {
            text = jsonMapper.writeValueAsString(value);
        }
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }
}