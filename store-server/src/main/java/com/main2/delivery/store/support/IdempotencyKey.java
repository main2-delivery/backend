package com.main2.delivery.store.support;

import java.util.regex.Pattern;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.exception.StoreErrorCode;

// [목적] Idempotency-Key 헤더 값 확인. 화면이 모달을 열 때 만든 요청 번호 (UUID)
//  없으면 null (예전처럼 처리), 있으면 영문·숫자·하이픈·밑줄 8~64자
public final class IdempotencyKey {
    public static final String HEADER = "Idempotency-Key";
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private IdempotencyKey(){
    }

    public static String normalize(String raw){
        if (raw == null || raw.isBlank()){
            return null;
        }
        String key = raw.strip();
        if (!FORMAT.matcher(key).matches()){
            throw new BusinessException(StoreErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
        return key;
    }
}
