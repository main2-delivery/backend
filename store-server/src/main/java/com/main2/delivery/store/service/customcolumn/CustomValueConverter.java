package com.main2.delivery.store.service.customcolumn;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.CustomColumnRow;

// [목적] 요청의 customValues(항목 번호 → 값)를 검사해서 DB 에 넣을 형태(cf_번호 → String/BigDecimal/LocalDate/null)로 바꿈
// 하나라도 틀리면 예외 → 서비스가 DB 에 쓰기 전에 부르므로 아무것도 저장되지 않음
public final class CustomValueConverter {

    private static final int TEXT_MAX_LENGTH = 255;     // VARCHAR(255)
    private static final int NUMBER_MAX_INTEGER = 12;   // DECIMAL(15,3) → 정수 12자리
    private static final int NUMBER_MAX_FRACTION = 3;   //                 소수 3자리

    private CustomValueConverter() {}

    public static Map<String, Object> convert(Map<Long, Object> customValues, List<CustomColumnRow> columns){
        Map<String, Object> result = new LinkedHashMap<>();
        if (customValues == null || customValues.isEmpty()){
            return result;
        }

        Map<Long, CustomColumnRow> byId = columns.stream()
                .collect(Collectors.toMap(CustomColumnRow::customColumnId, Function.identity()));

        for (Map.Entry<Long, Object> entry : customValues.entrySet()){
            CustomColumnRow column = byId.get(entry.getKey());
            if (column == null){
                throw new BusinessException(StoreErrorCode.CUSTOM_VALUE_UNKNOWN_COLUMN,
                        "없는 항목입니다. (번호 " + entry.getKey() + ")");
            }
            result.put(CustomColumnRow.columnName(column.customColumnId()), toDbValue(column, entry.getValue()));
        }
        return result;
    }

    private static Object toDbValue(CustomColumnRow column, Object value){
        if (value == null){
            return null;                        // 칸 비우기
        }
        return switch (column.type()){
            case TEXT -> toText(column, value);
            case NUMBER -> toNumber(column, value);
            case DATE -> toDate(column, value);
        };
    }

    // [목적] 글자만, 앞뒤 공백 제거, 빈 글은 빈칸(null)으로
    private static String toText(CustomColumnRow column, Object value){
        if (!(value instanceof String text)){
            throw invalid(column, "글자여야 합니다.");
        }
        String stripped = text.strip();
        if (stripped.isEmpty()){
            return null;
        }
        if (stripped.length() > TEXT_MAX_LENGTH){
            throw invalid(column, TEXT_MAX_LENGTH + "자 이하여야 합니다.");
        }
        return stripped;
    }

    // [목적] 숫자 또는 숫자 모양 글자("1200") 허용. DECIMAL(15,3)에 들어가는지 확인 (반올림해서 몰래 바꾸지 않음)
    private static BigDecimal toNumber(CustomColumnRow column, Object value){
        BigDecimal number;
        try{
            if (value instanceof Number || value instanceof String){
                String text = value.toString().strip();
                if (text.isEmpty()){
                    return null;                // 화면 입력칸을 지운 경우
                }
                number = new BigDecimal(text);
            } else {
                throw invalid(column, "숫자여야 합니다.");
            }
        } catch (NumberFormatException e){
            throw invalid(column, "숫자여야 합니다.");
        }

        BigDecimal stripped = number.stripTrailingZeros();
        int fraction = Math.max(stripped.scale(), 0);
        int integer = stripped.precision() - stripped.scale();
        if (fraction > NUMBER_MAX_FRACTION){
            throw invalid(column, "소수점 아래 " + NUMBER_MAX_FRACTION + "자리까지만 입력할 수 있습니다.");
        }
        if (integer > NUMBER_MAX_INTEGER){
            throw invalid(column, "정수 부분은 " + NUMBER_MAX_INTEGER + "자리까지만 입력할 수 있습니다.");
        }
        return number;
    }

    // [목적] "2026-12-20" 형식만
    private static LocalDate toDate(CustomColumnRow column, Object value){
        if (!(value instanceof String text)){
            throw invalid(column, "날짜(yyyy-MM-dd)여야 합니다.");
        }
        String stripped = text.strip();
        if (stripped.isEmpty()){
            return null;
        }
        try{
            return LocalDate.parse(stripped);
        } catch (DateTimeParseException e){
            throw invalid(column, "날짜(yyyy-MM-dd)여야 합니다.");
        }
    }

    private static BusinessException invalid(CustomColumnRow column, String reason){
        return new BusinessException(StoreErrorCode.CUSTOM_VALUE_INVALID,
                "'" + column.label() + "' 항목은 " + reason);
    }
}