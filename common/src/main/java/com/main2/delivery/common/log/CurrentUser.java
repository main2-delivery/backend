package com.main2.delivery.common.log;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.main2.delivery.common.security.LoginUser;

// 지금 요청의 로그인 사용자 (#69)
// SecurityContext는 요청 스레드에 붙어 있음(ThreadLocal) → 반드시 요청 스레드에서 꺼내고, 비동기로는 값만 넘김
public final class CurrentUser {

    private CurrentUser() {
    }

    // 없으면 null (스케줄러·MQ 핸들러·비로그인)
    public static LoginUser get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        if (authentication.getPrincipal() instanceof LoginUser user) {
            return user;
        }
        return null;
    }
}